package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.bukkit.Location;
import org.bukkit.entity.Mob;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.interaction.CastChecks;

/** Spigot 26.3 exposes no Bukkit pathfinder. Use its mapped, public navigation API for real walking. */
final class CompanionPath {
    private static Methods api;
    private static boolean unsupported;
    private final Object navigation;

    private static final class Methods {
        final Method handle, navigation, find, length, node, move, stop;
        final Field x, y, z;

        Methods() throws ReflectiveOperationException {
            handle = Class.forName("org.bukkit.craftbukkit.entity.CraftMob").getMethod("getHandle");
            navigation = handle.getReturnType().getMethod("getNavigation");
            var navigator = navigation.getReturnType();
            find = navigator.getMethod("createPath", double.class, double.class, double.class, int.class);
            var path = find.getReturnType();
            length = path.getMethod("getNodeCount");
            node = path.getMethod("getNode", int.class);
            x = node.getReturnType().getField("x");
            y = node.getReturnType().getField("y");
            z = node.getReturnType().getField("z");
            move = navigator.getMethod("moveTo", path, double.class);
            stop = navigator.getMethod("stop");
        }
    }

    private CompanionPath(Object navigation) {
        this.navigation = navigation;
    }

    static CompanionPath of(Mob mob) {
        if (unsupported) return null;
        try {
            if (api == null) api = new Methods();
            return new CompanionPath(api.navigation.invoke(api.handle.invoke(mob)));
        } catch (ReflectiveOperationException | LinkageError failure) {
            unsupported = true;
            ProjectSevenHavens.log.warning("Companion navigation unavailable on this Spigot build: "
                    + failure.getClass().getSimpleName());
            return null;
        }
    }

    void walk(WhistleCall cast, Mob mob, Location destination) {
        try {
            Object path = api.find.invoke(navigation, destination.getX(), destination.getY(), destination.getZ(), 1);
            int steps = path == null ? 0 : (int) api.length.invoke(path);
            int size = BloodRules.animal_path_size(steps);
            if (size == 0) { stop(); return; }
            Location previous = mob.getLocation();
            double[] nodes = new double[size];
            for (int i = 0; i < steps; i++) {
                Object point = api.node.invoke(path, i);
                nodes[i * 6] = api.x.getInt(point);
                nodes[i * 6 + 1] = api.y.getInt(point);
                nodes[i * 6 + 2] = api.z.getInt(point);
            }
            long checks = BloodRules.finaltalent_path(previous.getX(), previous.getY(), previous.getZ(), steps, nodes);
            if (checks == 0) {
                stop();
                return;
            }
            for (int i = 0; i < steps; i++) {
                int j = i * 6;
                Location next = new Location(mob.getWorld(), nodes[j], nodes[j + 1], nodes[j + 2]);
                var motion = new org.bukkit.util.Vector(nodes[j + 3], nodes[j + 4], nodes[j + 5]);
                for (long route = checks; route != 0; route >>>= 4) {
                    boolean allowed = switch ((int) (route & 15)) {
                        case 1 -> AirMovementRoute.permitted(cast, previous, motion);
                        case 2 -> CastChecks.permitted(cast, next);
                        case 3 -> cast.owns(mob);
                        default -> throw new IllegalStateException("Unknown walking check");
                    };
                    if (!allowed) { stop(); return; }
                }
                previous = next;
            }
            boolean owned = cast.owns(mob);
            var decision154 = BloodGate.CompanionPath_walk_decision1.observe(owned);
            if (decision154.probe == 2) decision154 = decision154.observe(mob.getTarget() != null);
            boolean targeting = decision154.accept();
            double speed = BloodRules.animal_speed(owned, targeting,
                    owned && !targeting && mob.getWorld() == destination.getWorld());
            var effectGate30 = BloodGate.CompanionPath_walk_effect1.observe(speed > 0);
            if (effectGate30.probe == 2) effectGate30 = effectGate30.observe(CastChecks.active(cast));
            if (effectGate30.accept()) api.move.invoke(navigation, path, speed);
        } catch (ReflectiveOperationException failure) {
            stop();
        }
    }

    void stop() {
        try {
            api.stop.invoke(navigation);
        } catch (ReflectiveOperationException failure) {
            ProjectSevenHavens.log.warning("Could not stop a companion's navigation.");
        }
    }
}
