package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
        var gate1995 = BloodGate.Paint_Paint_gate1.observe(bPlayer == null);
        if (gate1995.probe == 2) gate1995 = gate1995.observe(bPlayer.canBend(this));
        if (gate1995.accept()) return;
        cooldown = SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_Paint_Cooldown);
        duration = SpiritModule.getConfig().getLong(PATH + "Duration", BloodTuning.Read_Paint_Duration);
        if (!beginSelection()) return;
        var gate1996 = BloodGate.Paint_Paint_gate2.observe(selectedAtOrigin(castWorld));
        if (gate1996.probe == 2) gate1996 = gate1996.observe(bPlayer.canBend(this));
        if (gate1996.probe == 3) gate1996 = gate1996.observe(isRemoved());
        if (gate1996.probe == 4) gate1996 = gate1996.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate1996.accept()) { remove(); return; }
        if (punch) punch();
    }

    public static void input(Player player, boolean punch) {
        Paint cast = getAbility(player, Paint.class);
        if (cast != null && cast.castWorld != player.getWorld()) { cast.remove(); cast = null; }
        if (cast == null) new Paint(player, punch);
        else {
            var liveBranch593 = BloodGate.Paint_input_branch1.observe(punch);
            if (liveBranch593.probe == 2) liveBranch593 = liveBranch593.observe(cast.bPlayer.canBend(cast));
            if (liveBranch593.accept()) cast.punch();
        }
    }

    /** A quick release and re-press may arrive between two progress ticks. */
    public static void release(Player player) {
        Paint cast = getAbility(player, Paint.class);
        var effectGate370 = BloodGate.Paint_release_effect1.observe(cast != null);
        if (effectGate370.probe == 2) effectGate370 = effectGate370.observe(cast.isRemoved());
        if (effectGate370.accept()) cast.suppressed = false;
    }

    private void punch() {
        if (BloodGate.Paint_sneakEdge.observe(player.isSneaking()).accept()) {
            marks.clear();
            lastPoint = null;
            suppressed = true;
        } else add(true);
        bPlayer.addCooldown(this);
    }

    public static boolean sample(Player player, org.bukkit.block.Block block) {
        var registered = getAbility(Paint.class);
        var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
        var gate1997 = BloodGate.Paint_sample_gate1.observe(registered == null);
        if (gate1997.probe == 2) gate1997 = gate1997.observe(profile == null);
        if (gate1997.probe == 3) gate1997 = gate1997.observe(block == null);
        if (gate1997.probe == 4) gate1997 = gate1997.observe(block.getWorld() != player.getWorld());
        if (gate1997.probe == 5) gate1997 = gate1997.observe(SelfScale.ownsModeInput(player));
        if (gate1997.probe == 6) gate1997 = gate1997.observe(com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player));
        if (gate1997.probe == 7) gate1997 = gate1997.observe(profile.canBend(registered));
        if (gate1997.probe == 8) gate1997 = gate1997.observe(loaded(block.getLocation()));
        if (gate1997.accept()) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        double raw = rawRange();
        Location center = block.getLocation().add(.5, .5, .5);
        double reach = BloodRules.finalselfward_reach(raw, true, eye.distanceSquared(center));
        var gate1998 = BloodGate.Paint_sample_gate2.observe(reach < 0);
        if (gate1998.probe == 2) gate1998 = gate1998.observe(loadedRay(eye, reach));
        if (gate1998.accept()) return false;
        var ray = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, org.bukkit.FluidCollisionMode.NEVER, false);
        var gate1999 = BloodGate.Paint_sample_gate3.observe(ray == null);
        if (gate1999.probe == 2) gate1999 = gate1999.observe(block.equals(ray.getHitBlock()));
        if (gate1999.probe == 3) gate1999 = gate1999.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(player, "Paint", center));
        if (gate1999.accept()) return false;
        selectColor(player, block.getBlockData().getMapColor().asRGB());
        return true;
    }

    private static double rawRange() {
        return SpiritModule.getConfig().getDouble(PATH + "Range", BloodTuning.Read_Paint_Range);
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
        double range = BloodRules.finalselfward_reach(rawRange(), false, 0);
        if (!loadedRay(eye, range)) return;
        var trace = eye.getWorld().rayTraceBlocks(eye, direction, range, org.bukkit.FluidCollisionMode.NEVER, true);
        Location point = trace == null ? eye.clone().add(direction.multiply(range))
                : trace.getHitPosition().toLocation(eye.getWorld()).subtract(direction.multiply(.06));
        var gate2000 = BloodGate.Paint_add_gate1.observe(loaded(point));
        if (gate2000.probe == 2) gate2000 = gate2000.observe(point.getBlock().getType().isSolid());
        if (gate2000.probe == 3) gate2000 = gate2000.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point));
        if (gate2000.accept()) return;
        double gap = manual || lastPoint == null ? Double.POSITIVE_INFINITY : lastPoint.distanceSquared(point);
        int action = BloodRules.tether_mark(manual, gap, marks.size());
        if (action == 0) return;
        if (action == 2) marks.removeFirst();
        var casts = java.util.List.copyOf(getAbilities(Paint.class));
        if (!casts.isEmpty()) {
            long[] queues = new long[2 * casts.size()];
            for (int i = 0; i < casts.size(); i++) {
                var queue = casts.get(i).marks;
                queues[2 * i] = queue.size();
                if (!queue.isEmpty()) queues[2 * i + 1] = queue.getFirst().expires();
            }
            int evict = BloodRules.tether_evict(queues);
            if (evict >= 0) casts.get(evict).marks.removeFirst();
        }
        int rgb = player.getPersistentDataContainer().getOrDefault(new org.bukkit.NamespacedKey(SpiritModule.plugin, "paint_color"),
                org.bukkit.persistence.PersistentDataType.INTEGER, 0x8fc8f5);
        double size = SpiritModule.getConfig().getDouble(PATH + "DustSize", BloodTuning.Read_Paint_DustSize);
        double[] ink = new double[2];
        long expires = BloodRules.finalselfward_mark(getCurrentTick(), duration, rgb, size, ink);
        marks.addLast(new Mark(point, new DustOptions(Color.fromRGB((int) ink[0]), (float) ink[1]), expires));
        lastPoint = point;
    }

    @Override
    public void progress() {
        var gate2001 = BloodGate.Paint_progress_gate1.observe(player.isOnline());
        if (gate2001.probe == 2) gate2001 = gate2001.observe(player.isDead());
        if (gate2001.probe == 3) gate2001 = gate2001.observe(player.getWorld() != castWorld);
        if (gate2001.probe == 4) gate2001 = gate2001.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate2001.accept()) { remove(); return; }
        boolean drawing = drawing();
        int action = BloodRules.ghosts_paint(getRunningTicks(), drawing, suppressed, player.isSneaking(),
                SpiritModule.getConfig().getInt(PATH + "DrawInterval", BloodTuning.Read_Paint_DrawInterval));
        suppressed = action < 0;
        if (action > 0) add(false);
        long now = getCurrentTick();
        if (!marks.isEmpty()) {
            long[] deadlines = new long[marks.size()];
            int index = 0;
            for (Mark mark : marks) deadlines[index++] = mark.expires();
            BloodRules.finalselfward_expire(now, deadlines);
            int[] cursor = {0};
            marks.removeIf(m -> deadlines[cursor[0]++] != 0 || !loaded(m.point())
                    || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, m.point()));
        }
        int interval = SpiritModule.getConfig().getInt(PATH + "RenderInterval", BloodTuning.Read_Paint_RenderInterval);
        int visibility = BloodRules.finalselfward_render(getRunningTicks(), interval, drawing, marks.size());
        if (visibility > 0) {
            for (Player viewer : castWorld.getPlayers()) {
                var at = viewer.getLocation();
                for (Mark mark : marks) if (at.distanceSquared(mark.point()) <= visibility)
                    viewer.spawnParticle(Particle.DUST, mark.point(), 1, 0, 0, 0, 0, mark.dust());
            }
        }
        var effectGate371 = BloodGate.Paint_progress_effect1.observe(visibility < 0);
        if (effectGate371.probe == 2) effectGate371 = effectGate371.observe(visibility > 0);
        if (effectGate371.probe == 3) effectGate371 = effectGate371.observe(drawing);
        if (effectGate371.probe == 4) effectGate371 = effectGate371.observe(marks.isEmpty());
        if (effectGate371.accept()) remove();
    }

    private boolean drawing() {
        var policy = BloodGate.Paint_drawing;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player.isSneaking();
                case 2 -> "Paint".equalsIgnoreCase(bPlayer.getBoundAbilityName());
                case 3 -> SelfScale.ownsModeInput(player);
                case 4 -> com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
                case 5 -> com.projectsevenhavens.BendingListener.spiritInputReserved(player, getName());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.Paint_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> suppressed;
                case 2 -> drawing();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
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
        return com.projectsevenhavens.util.BloodCatalog.Paint.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Paint.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Paint.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Paint.isSneakAbility;
    }
}
