package checks;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.bukkit.entity.Display;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Opt-in read-only observer for throwaway test worlds. No player or location data. */
public final class DisplayCoverage extends JavaPlugin implements Listener {
    private static final StackWalker STACK = StackWalker.getInstance();
    private static final class Counts {
        int total, moving, quiet, woke;
        int noFrames, brief, tiny, briefTiny, longest;
        float largest;
    }
    private static final class Watch {
        final Counts counts;
        boolean moving, quiet, woke;
        int frames;
        float largest;
        void sample(Display display) {
            var s = display.getTransformation().getScale();
            if (s.x == 0 || s.y == 0 || s.z == 0) return; // Hidden or pooled
            frames++;
            largest = Math.max(largest, Math.max(Math.abs(s.x), Math.max(Math.abs(s.y), Math.abs(s.z))));
        }
        void finish() {
            if (frames == 0) { counts.noFrames++; return; }
            counts.longest = Math.max(counts.longest, frames);
            counts.largest = Math.max(counts.largest, largest);
            if (frames < 3) counts.brief++;
            if (largest <= .16f) {
                counts.tiny++;
                if (frames < 3) counts.briefTiny++;
            }
        }
        Watch(Counts counts) { this.counts = counts; counts.total++; }
    }
    private final Map<String, Counts> paths = new TreeMap<>();
    private final Map<String, int[]> events = new TreeMap<>();
    private void count(com.projectsevenhavens.ability.Ability ability, int stage) {
        if (ability instanceof com.projectsevenhavens.ability.CoreAbility cast && cast.getPlayer() != null
                && (stage < 2 || cast.isStarted())) {
            events.computeIfAbsent(cast.getName(), ignored -> new int[4])[stage]++;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void start(com.projectsevenhavens.event.AbilityStartEvent event) {
        count(event.getAbility(), event.isCancelled() ? 0 : 1);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void progress(com.projectsevenhavens.event.AbilityProgressEvent event) {
        count(event.getAbility(), 2);
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void end(com.projectsevenhavens.event.AbilityEndEvent event) {
        count(event.getAbility(), 3);
    }
    private final Map<Display, Watch> active = new IdentityHashMap<>();
    private boolean badPeriod;

    @Override public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::sample, 1, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void spawned(EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof Display display)) return;
        String path = STACK.walk(frames -> frames.map(StackWalker.StackFrame::getClassName)
                .filter(name -> name.startsWith("com.projectsevenhavens."))
                .map(name -> name.substring(name.lastIndexOf('.') + 1).split("[$]")[0])
                .filter(name -> !name.equals("DisplaySpawn") && !name.equals("MovingBlock")
                        && !name.equals("CoreAbility") && !name.equals("BendingManager"))
                .distinct().limit(5).collect(Collectors.joining(">")));
        if (!path.isEmpty()) active.put(display, new Watch(paths.computeIfAbsent(path, key -> new Counts())));
    }

    private void sample() {
        active.entrySet().removeIf(entry -> {
            Display part = entry.getKey();
            Watch w = entry.getValue();
            if (!part.isValid()) { w.finish(); return true; }
            w.sample(part);
            int travel = part.getTeleportDuration(), pose = part.getInterpolationDuration();
            if (!badPeriod && (!valid(travel) || !valid(pose))) {
                badPeriod = true;
                paths.forEach((path, counts) -> {
                    if (counts == w.counts) getLogger().info("PSH_DISPLAY_PERIOD " + path
                            + " travel=" + travel + " pose=" + pose);
                });
            }
            if (travel == 3 || pose == 3) {
                if (!w.moving) { w.moving = true; w.counts.moving++; }
                if (w.quiet && !w.woke) { w.woke = true; w.counts.woke++; }
            }
            if (!w.quiet && (travel == 6 || pose == 6)) { w.quiet = true; w.counts.quiet++; }
            return false;
        });
    }

    private boolean valid(int ticks) { return ticks == 0 || ticks == 3 || ticks == 6; }

    @Override public void onDisable() {
        events.forEach((name, n) -> getLogger().info("PSH_SIM_CAST " + name + " " + n[0] + " " + n[1] + " " + n[2] + " " + n[3]));
        active.values().forEach(Watch::finish);
        active.clear();
        paths.forEach((path, c) -> getLogger().info("PSH_DISPLAY " + path + " " + c.total + " "
                + c.moving + " " + c.quiet + " " + c.woke));
        paths.forEach((path, c) -> getLogger().info("PSH_VISIBLE " + path + " " + c.total + " "
                + c.noFrames + " " + c.brief + " " + c.tiny + " " + c.briefTiny + " " + c.longest + " " + c.largest));
        if (badPeriod) getLogger().warning("PSH_DISPLAY_BAD_PERIOD");
        getLogger().info("PSH_DISPLAY_END");
    }
}
