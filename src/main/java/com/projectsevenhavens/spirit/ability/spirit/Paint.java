package com.projectsevenhavens.spirit.ability.spirit;

import java.util.Random;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Paint extends SpiritAbility {

    private static final String PATH = "Abilities.Spirits.Neutral.Paint.";
    private record Mark(Location point, DustOptions dust, long expires) {}
    private final java.util.Deque<Mark> marks = new java.util.ArrayDeque<>();
    private boolean suppressed;
    private long cooldown;
    private long duration;

    public Paint(Player player) {
        this(player, true);
    }

    private Paint(Player player, boolean punch) {
        super(player);
        if (!bPlayer.canBend(this)) return;
        cooldown = SpiritModule.getConfig().getLong(PATH + "Cooldown", 50);
        duration = Math.clamp(SpiritModule.getConfig().getLong(PATH + "Duration", 30000), 50, 60000);
        start();
        if (punch && isStarted() && !isRemoved()) punch();
    }

    public static void input(Player player, boolean punch) {
        Paint cast = getAbility(player, Paint.class);
        if (cast == null) new Paint(player, punch);
        else if (punch && cast.bPlayer.canBend(cast)) cast.punch();
    }

    private void punch() {
        if (player.isSneaking()) {
            marks.clear();
            suppressed = true;
        } else add(true);
        bPlayer.addCooldown(this);
    }

    public static void sample(Player player, org.bukkit.block.Block block) {
        var registered = getAbility(Paint.class);
        var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
        if (registered == null || profile == null || !profile.canBend(registered) || !block.equals(player.getTargetBlockExact(3))
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(player, "Paint", block.getLocation())) return;
        selectColor(player, block.getBlockData().getMapColor().asRGB());
    }

    public static void selectColor(Player player, int rgb) {
        player.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(SpiritModule.plugin, "paint_color"), org.bukkit.persistence.PersistentDataType.INTEGER, rgb);
        player.sendMessage(String.format("Paint colour: #%06x", rgb));
    }

    private void add(boolean manual) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        double range = Math.clamp(SpiritModule.getConfig().getDouble(PATH + "Range", 3), .25, 3);
        var trace = eye.getWorld().rayTraceBlocks(eye, direction, range, org.bukkit.FluidCollisionMode.NEVER, true);
        Location point = trace == null ? eye.clone().add(direction.multiply(range))
                : trace.getHitPosition().toLocation(eye.getWorld()).subtract(direction.multiply(.06));
        if (point.getBlock().getType().isSolid() || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point)) return;
        Mark last = marks.peekLast();
        if (!manual && last != null && last.point().getWorld().equals(point.getWorld()) && last.point().distanceSquared(point) < .0225) return;
        if (marks.size() >= 64) marks.removeFirst();
        var casts = getAbilities(Paint.class);
        if (casts.stream().mapToInt(p -> p.marks.size()).sum() >= 256) {
            casts.stream().filter(p -> !p.marks.isEmpty()).min(java.util.Comparator.comparingLong(p -> p.marks.getFirst().expires()))
                    .ifPresent(p -> p.marks.removeFirst());
        }
        int rgb = player.getPersistentDataContainer().getOrDefault(new org.bukkit.NamespacedKey(SpiritModule.plugin, "paint_color"),
                org.bukkit.persistence.PersistentDataType.INTEGER, 0x8fc8f5);
        marks.addLast(new Mark(point, new DustOptions(Color.fromRGB(rgb & 0xffffff), (float) Math.clamp(SpiritModule.getConfig().getDouble(PATH + "DustSize", 1), .01, 4)), System.currentTimeMillis() + duration));
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead()) { remove(); return; }
        boolean drawing = player.isSneaking() && "Paint".equalsIgnoreCase(bPlayer.getBoundAbilityName()) && bPlayer.canBendIgnoreBindsCooldowns(this);
        if (!player.isSneaking()) suppressed = false;
        int drawInterval = Math.max(1, SpiritModule.getConfig().getInt(PATH + "DrawInterval", 1));
        if (drawing && !suppressed && getRunningTicks() % drawInterval == 0) add(false);
        long now = System.currentTimeMillis();
        marks.removeIf(m -> m.expires() <= now || !m.point().getWorld().equals(player.getWorld())
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, m.point()));
        int renderInterval = Math.max(1, SpiritModule.getConfig().getInt(PATH + "RenderInterval", 1));
        if (getRunningTicks() % renderInterval == 0) for (Mark mark : marks) mark.point().getWorld().spawnParticle(Particle.DUST, mark.point(), 1, 0, 0, 0, 0, mark.dust());
        if (!drawing && marks.isEmpty()) remove();
    }

    @Override    public long getCooldown() {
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