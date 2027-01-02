package com.projectsevenhavens.util;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.configuration.ConfigManager;
import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import static java.lang.foreign.ValueLayout.*;

/**
 * Required synchronous Blood runtime. No player objects, world references
 * or Bukkit callbacks pass through the native boundary. Each result is copied
 * out before a caller can invoke a hook (including a re-entrant cast).
 */
public final class BloodGeometry {
    private static final String VERSION = "0.5.1";
    private static final String OS = System.getProperty("os.name", "");
    private static final boolean WINDOWS = OS.startsWith("Windows");
    private static final int GRID = 1, PAIRS = 2, DISK = 3, SOURCES = 4;
    private static volatile BloodGeometry active;
    private record Startup(ProjectSevenHavens plugin, Thread thread) {}
    private static volatile Startup pending;
    private static boolean armed, startupFailed;

    private final Thread owner = Thread.currentThread();
    private final JavaPlugin plugin;
    private Arena arena;
    private MemorySegment doubles;
    private MemorySegment integers;
    private final MethodHandle batch, trap, enter, leave;
    private final long[] uses = new long[5];
    private final LongAdder[] calls = new LongAdder[BloodRules.GROUPS.length];
    private final ThreadLocal<MemorySegment> frames = new ThreadLocal<>();
    private boolean registered;
    private volatile boolean failed;
    private boolean tearingDown;

    /** Reserve one pre-enable window for this plugin loader. No native work in the constructor. */
    public static synchronized void armStartup(ProjectSevenHavens plugin) {
        if (armed || plugin.isEnabled()) throw new IllegalStateException("Invalid Blood startup");
        armed = true;
        pending = new Startup(plugin, Thread.currentThread());
    }

    // A dependent plugin may construct a display or read a public static field
    // while Spigot is still loading plugins. Only that loader thread may open
    // the library early. Do not link the tables here: one may be in <clinit>.
    private static BloodGeometry runtime() {
        var current = active;
        if (current != null) return current;
        var startup = pending;
        if (startup == null || startup.thread() != Thread.currentThread()) return null;
        pending = null;
        startupFailed = true;
        var host = startup.plugin();
        try {
            if (!ConfigManager.Bootstrap.preflight(host)) return null;
            active = open(host);
            startupFailed = false;
            return active;
        } catch (IOException | RuntimeException | LinkageError failure) {
            host.getLogger().severe("Cannot prepare Blood during plugin loading ("
                    + failure.getClass().getSimpleName() + "). ProjectSevenHavens will remain disabled.");
            return null;
        }
    }

    public static boolean install(JavaPlugin plugin) {
        var prepared = active;
        if (plugin != ProjectSevenHavens.plugin || !plugin.isEnabled() || !plugin.getServer().isPrimaryThread()
                || (prepared != null && (prepared.plugin != plugin || prepared.owner != Thread.currentThread()))) {
            throw new IllegalStateException("Blood installation requires the enabling plugin and server thread.");
        }
        pending = null;
        try {
            // Validate again even if a dependent needed the library earlier.
            // Configuration may have changed between construction and enable.
            if (startupFailed || (prepared != null && prepared.failed) || !ConfigManager.Bootstrap.preflight(plugin)) {
                shutdown();
                return false;
            }
            if (prepared == null) active = open(plugin);
            BloodCatalog.link();
            BloodTuning.link();
            BloodGate.link();
        } catch (IOException | RuntimeException | LinkageError failure) {
            shutdown();
            plugin.getLogger().log(Level.SEVERE, "Blood is required. Cannot enable ProjectSevenHavens.", failure);
            return false;
        }
        String platform = WINDOWS ? "Windows x64" : "Linux x64";
        plugin.getLogger().info("Blood " + VERSION + " active (" + platform + ", " + BloodRules.COUNT + " gameplay functions).");
        var command = plugin.getCommand("hb");
        if (command != null) command.setExecutor((sender, cmd, label, args) -> {
            BloodGeometry current = active;
            if (current == null || current.failed) {
                sender.sendMessage("§cBlood failed. ProjectSevenHavens is shutting down.");
            } else {
                long[] n = current.uses;
                sender.sendMessage("§aProjectSevenHavens §7· Blood active §8| §fCalls this session");
                long total = 0;
                for (var counter : current.calls) total += counter.sum();
                sender.sendMessage("§7Gameplay §f" + total + "  §7Native functions §f" + BloodRules.COUNT + "  §8/§7hb details");
                sender.sendMessage("§7Block scans §f" + n[GRID] + "  §7Sources §f" + n[SOURCES]
                        + "  §7Surge §f" + n[DISK] + "  §7Collisions §f" + n[PAIRS]);
                if (args.length == 1 && args[0].equalsIgnoreCase("details")) {
                    var row = new java.util.StringJoiner("   ");
                    for (int i = 0; i < current.calls.length; i++) {
                        row.add("§7" + BloodRules.GROUPS[i] + " §f" + current.calls[i].sum());
                        if (i % 4 == 3 || i == current.calls.length - 1) {
                            sender.sendMessage(row.toString());
                            row = new java.util.StringJoiner("   ");
                        }
                    }
                }
            }
            return true;
        });
        return true;
    }

    private static BloodGeometry open(JavaPlugin plugin) throws IOException {
        Path path = library(plugin);
        // Java 25's default policy permits access with a warning. A module permission
        // check alone would incorrectly reject that ordinary Spigot configuration.
        try {
            return new BloodGeometry(path, plugin);
        } catch (IllegalCallerException denied) {
            plugin.getLogger().severe("Java denied native access to Blood. Ask your host to allow native access "
                    + "for classpath plugins. On Java 25, --enable-native-access=ALL-UNNAMED before -jar "
                    + "grants access to all such plugins.");
            throw denied;
        }
    }

    private static Path library(JavaPlugin plugin) throws IOException {
        String arch = System.getProperty("os.arch");
        if ((!WINDOWS && !"Linux".equalsIgnoreCase(OS))
                || !("amd64".equalsIgnoreCase(arch) || "x86_64".equalsIgnoreCase(arch))) {
            throw new IOException("Blood requires an x86-64 JVM on Windows or Linux.");
        }
        String stem = WINDOWS ? "havens" : "libhavens";
        String suffix = WINDOWS ? ".dll" : ".so";
        String resource = stem + suffix;
        try (var in = plugin.getResource(resource)) {
            if (in == null) throw new IOException("Missing embedded Blood library " + resource + ".");
            var folder = plugin.getDataFolder().toPath().toAbsolutePath();
            Files.createDirectories(folder);
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unexpected plugin data path.");
            byte[] binary = in.readAllBytes();
            // A previously extracted library may still be mapped by this JVM.
            // Install each distinct build separately and never replace a loaded library.
            String digest;
            try {
                digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(binary));
            } catch (NoSuchAlgorithmException missing) {
                throw new IOException("SHA-256 is required to identify the Blood library.", missing);
            }
            Path file = folder.resolve(stem + "-" + VERSION + "-" + digest + suffix);
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                Path incoming = Files.createTempFile(folder, ".havens-", ".tmp");
                try {
                    Files.write(incoming, binary, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                    verify(incoming, binary);
                    Files.move(incoming, file);
                } finally {
                    Files.deleteIfExists(incoming);
                }
            }
            verify(file, binary);
            return file;
        }
    }

    private static void verify(Path file, byte[] binary) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                || Files.size(file) != binary.length || !Arrays.equals(binary, Files.readAllBytes(file))) {
            throw new IOException("Native file differs from the bundled library.");
        }
    }

    private BloodGeometry(Path path, JavaPlugin plugin) {
        this.plugin = plugin;
        // The native runtime has a thread-exit hook. Its code must remain
        // mapped through JVM exit, even after the two scratch slices close.
        SymbolLookup dll = SymbolLookup.libraryLookup(path, Arena.global());
        Linker linker = Linker.nativeLinker();
        enter = linker.downcallHandle(dll.findOrThrow("blood_thread_enter"), FunctionDescriptor.of(JAVA_INT));
        leave = linker.downcallHandle(dll.findOrThrow("blood_thread_leave"), FunctionDescriptor.ofVoid());
        trap = linker.downcallHandle(dll.findOrThrow("blood_last_trap_code"), FunctionDescriptor.of(JAVA_INT));
        batch = linker.downcallHandle(dll.findOrThrow("hb_batch"),
                FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_LONG, ADDRESS, JAVA_LONG, JAVA_INT, JAVA_INT, JAVA_INT));
        try {
            reserve(4096, 17 * 17 * 17 * 3);
            if ((int) enter.invokeExact() != 0) throw new IllegalStateException("Blood registration failed");
            registered = true;
            if (call(0, 0, 0) != 5001) throw new IllegalStateException("Blood ABI mismatch");
            for (int i = 0; i < calls.length; i++) calls[i] = new LongAdder();
            BloodRules.link(dll);
        } catch (Throwable failure) {
            release();
            if (failure instanceof VirtualMachineError fatal) throw fatal;
            throw new IllegalStateException("Cannot initialize Blood", failure);
        }
    }

    /** Keep the registered thread available to restore terrain, flight and data after a failed rule. */
    public static void shutdown(JavaPlugin plugin, Runnable cleanup) {
        var current = active;
        if (current != null) {
            if (current.plugin != plugin || current.owner != Thread.currentThread()) {
                throw new IllegalStateException("Blood shutdown requires the owning plugin and server thread.");
            }
            if (current.tearingDown) return;
            current.tearingDown = true;
        }
        try {
            cleanup.run();
        } finally {
            shutdown();
        }
    }

    public static void shutdown() {
        pending = null;
        var prior = active;
        active = null;
        if (prior != null) prior.release();
    }

    private void release() {
        frames.remove();
        try {
            if (registered && owner == Thread.currentThread()) leave.invokeExact();
        } catch (Throwable error) {
            plugin.getLogger().log(Level.WARNING, "Blood thread cleanup failed.", error);
        } finally {
            registered = false;
            if (arena != null && owner == Thread.currentThread()) arena.close();
        }
    }

    // Gameplay calls carry only scalars and slices. The Spigot thread stays
    // registered for the plugin lifetime. Worker threads borrow the runtime
    // only during a call and never touch the main-thread geometry buffers.
    static BloodGeometry beginRule() {
        var g = runtime();
        if (g == null || (g.failed && !(Thread.currentThread() == g.owner && g.tearingDown)))
            throw new IllegalStateException("Blood is offline");
        if (Thread.currentThread() != g.owner) {
            try {
                if ((int) g.enter.invokeExact() != 0) throw new IllegalStateException("Blood registration failed");
            } catch (Throwable problem) {
                throw g.ruleFailure("thread registration", problem);
            }
        }
        return g;
    }

    MemorySegment arguments(long bytes) {
        var frame = frames.get();
        if (frame == null || frame.byteSize() < bytes) {
            frame = Arena.ofAuto().allocate(Math.max(1024L, bytes), 8);
            frames.set(frame);
        }
        return frame;
    }

    void acceptRule(int group) throws Throwable {
        int code = (int) trap.invokeExact();
        if (code != 0) throw new IllegalStateException("Blood trap " + code);
        calls[group].increment();
    }

    RuntimeException ruleFailure(String function, Throwable error) {
        if (error instanceof VirtualMachineError fatal) throw fatal;
        return failure("Blood failed in " + function, error);
    }

    void endRule() {
        if (Thread.currentThread() == owner) return;
        try {
            leave.invokeExact();
        } catch (Throwable problem) {
            throw ruleFailure("thread release", problem);
        }
    }

    // Grow scratch space before writing either input. No slice escapes a call.
    private void reserve(int doubleCount, int intCount) {
        if (arena != null) {
            int dc = (int) (doubles.byteSize() / Double.BYTES);
            int ic = (int) (integers.byteSize() / Integer.BYTES);
            if (dc >= doubleCount && ic >= intCount) return;
            doubleCount = Math.max(dc, doubleCount);
            intCount = Math.max(ic, intCount);
            arena.close();
        }
        arena = Arena.ofConfined();
        doubles = arena.allocate(JAVA_DOUBLE, doubleCount);
        integers = arena.allocate(JAVA_INT, intCount);
    }

    private static BloodGeometry require() {
        var g = runtime();
        if (g == null || g.failed) throw new IllegalStateException("Blood geometry is offline");
        if (Thread.currentThread() != g.owner) throw g.failure("Blood geometry called off the server thread", null);
        return g;
    }

    private synchronized IllegalStateException failure(String message, Throwable cause) {
        var error = new IllegalStateException(message, cause);
        if (!failed && active == this) {
            failed = true;
            plugin.getLogger().log(Level.SEVERE, "Blood failed. Disabling ProjectSevenHavens.", error);
            // End the failing cast now. Defer manager teardown until the server
            // is outside its event/tick iteration, rejecting all interim calls.
            if (plugin.isEnabled()) plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (active == this && plugin.isEnabled()) plugin.getServer().getPluginManager().disablePlugin(plugin);
            });
        }
        return error;
    }

    private int call(int op, int a, int b) {
        try {
            int result = (int) batch.invokeExact(doubles, doubles.byteSize() / Double.BYTES,
                    integers, integers.byteSize() / Integer.BYTES, op, a, b);
            int code = (int) trap.invokeExact();
            if (code != 0) throw new IllegalStateException("Blood trap " + code);
            if (result < 0) throw new IllegalStateException("Blood rejected request " + result);
            uses[op]++;
            return result;
        } catch (Throwable error) {
            if (error instanceof VirtualMachineError fatal) throw fatal;
            throw failure("Blood operation " + op + " failed (" + a + ", " + b + ")", error);
        }
    }

    private void put(int i, double v) { doubles.setAtIndex(JAVA_DOUBLE, i, v); }

    private void xyz(int i, Location p) {
        put(i, p.getX());
        put(i + 1, p.getY());
        put(i + 2, p.getZ());
    }

    private int[] readInts(int n) {
        var result = new int[n];
        MemorySegment.copy(integers, JAVA_INT, 0, result, 0, n);
        return result;
    }

    /** The caller supplies Bukkit's grid convention. */
    public static int[] sphere(Location p, double radius, boolean halfCell) {
        if (!(radius >= 0) || !Double.isFinite(radius)) throw new IllegalArgumentException("Invalid grid radius");
        int pad = (int) Math.ceil(radius + .5);
        int x = halfCell ? p.getBlockX() - pad : Location.locToBlock(p.getX() - radius);
        int y = halfCell ? p.getBlockY() - pad : Location.locToBlock(p.getY() - radius);
        int z = halfCell ? p.getBlockZ() - pad : Location.locToBlock(p.getZ() - radius);
        int nx = halfCell ? pad * 2 + 1 : Location.locToBlock(p.getX() + radius) - x + 1;
        int ny = halfCell ? pad * 2 + 1 : Location.locToBlock(p.getY() + radius) - y + 1;
        int nz = halfCell ? pad * 2 + 1 : Location.locToBlock(p.getZ() + radius) - z + 1;
        return sphere(p, radius, halfCell, x, y, z, nx, ny, nz);
    }

    public static int[] sphere(Location p, double radius, boolean halfCell,
                               int x, int y, int z, int nx, int ny, int nz) {
        var g = require();
        if (nx <= 0 || ny <= 0 || nz <= 0) throw new IllegalArgumentException("Invalid grid dimensions");
        int size = Math.multiplyExact(Math.multiplyExact(nx, ny), Math.multiplyExact(nz, 3));
        g.reserve(5, Math.max(6, size));
        g.xyz(0, p);
        g.put(3, radius * radius);
        g.put(4, halfCell ? .5 : 0);
        g.integers.setAtIndex(JAVA_INT, 0, x);
        g.integers.setAtIndex(JAVA_INT, 1, y);
        g.integers.setAtIndex(JAVA_INT, 2, z);
        g.integers.setAtIndex(JAVA_INT, 3, nx);
        g.integers.setAtIndex(JAVA_INT, 4, ny);
        g.integers.setAtIndex(JAVA_INT, 5, nz);
        int n = g.call(GRID, 0, 0);
        if (n > size || n % 3 != 0) throw g.failure("Invalid Blood grid size " + n, null);
        return g.readInts(n);
    }

    private void pack(List<Location> points, int start, World world) {
        int i = start;
        for (var p : points) {
            if (p.getWorld() != world) throw new IllegalArgumentException("Cross-world collision");
            xyz(i, p);
            i += 3;
        }
    }

    public record Pair(int left, int right, double distanceSquared) {}

    private double nearest(int left, int right) {
        int hit = call(PAIRS, left, right);
        if (hit == 0) return -1;
        double result = doubles.getAtIndex(JAVA_DOUBLE, 1);
        if (hit != 1 || !Double.isFinite(result) || result < 0)
            throw failure("Invalid Blood collision result", null);
        return result;
    }

    public static Pair nearestPair(List<Location> a, List<Location> b, World world, double radius) {
        var g = require();
        g.reserve(Math.toIntExact(2L + 3L * (a.size() + (long) b.size())), 2);
        g.put(0, radius * radius);
        g.put(1, Double.POSITIVE_INFINITY);
        g.pack(a, 2, world);
        g.pack(b, 2 + a.size() * 3, world);
        double distance = g.nearest(a.size(), b.size());
        if (distance < 0) return null;
        int i = g.integers.getAtIndex(JAVA_INT, 0), j = g.integers.getAtIndex(JAVA_INT, 1);
        if (i < 0 || i >= a.size() || j < 0 || j >= b.size())
            throw g.failure("Invalid Blood collision indexes", null);
        return new Pair(i, j, distance);
    }

    public static double contactDistance(Location left, Location right, double radius, double bestSquared) {
        var g = require();
        g.put(0, radius * radius);
        g.put(1, bestSquared);
        g.xyz(2, left);
        g.xyz(5, right);
        return g.nearest(1, 1);
    }

    static double[] disk(double[] basis, double[] trig) {
        if (trig.length != 72 || basis.length % 6 != 0) throw new IllegalArgumentException("Invalid disk basis");
        var g = require();
        int rings = basis.length / 6;
        g.reserve(Math.toIntExact(72L + 114L * rings), 0);
        MemorySegment.copy(trig, 0, g.doubles, JAVA_DOUBLE, 0, trig.length);
        MemorySegment.copy(basis, 0, g.doubles, JAVA_DOUBLE, trig.length * 8L, basis.length);
        int n = g.call(DISK, rings, 0);
        if (n != rings * 108) throw g.failure("Invalid Blood disk size " + n, null);
        var offsets = new double[n];
        MemorySegment.copy(g.doubles, JAVA_DOUBLE, (basis.length + trig.length) * 8L, offsets, 0, n);
        return offsets;
    }

    static int[] sources(int[] offsets, int x, int y, int z, Location feet, Location eye,
                         Vector forward, double range, boolean earth, boolean patch) {
        if (offsets.length % 3 != 0) throw new IllegalArgumentException("Invalid source offsets");
        var g = require();
        g.reserve(14, offsets.length);
        g.put(0, x); g.put(1, y); g.put(2, z);
        g.put(3, feet.getBlockX()); g.put(4, feet.getBlockY()); g.put(5, feet.getBlockZ());
        g.put(6, feet.getX()); g.put(7, feet.getZ());
        g.put(8, forward.getX()); g.put(9, forward.getZ());
        g.xyz(10, eye);
        g.put(13, range * range);
        MemorySegment.copy(offsets, 0, g.integers, JAVA_INT, 0, offsets.length);
        int n = g.call(SOURCES, offsets.length / 3, (earth ? 1 : 0) + (patch ? 2 : 0));
        if (n > offsets.length / 3) throw g.failure("Invalid Blood source count " + n, null);
        int[] selected = g.readInts(n);
        int previous = -1;
        for (int i : selected) {
            if (i <= previous || i >= offsets.length / 3) throw g.failure("Invalid Blood source index", null);
            previous = i;
        }
        return selected;
    }

    static IllegalStateException invalidDisk() {
        return require().failure("Invalid Blood Surge offset", null);
    }
}
