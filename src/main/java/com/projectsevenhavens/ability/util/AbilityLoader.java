package com.projectsevenhavens.ability.util;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import sun.reflect.ReflectionFactory;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.event.AbilityLoadEvent;

public class AbilityLoader<T> {

	private final Plugin plugin;
	private final ClassLoader loader;
	private final String path;

	public AbilityLoader(final JavaPlugin plugin, final String packageBase) {
		this.plugin = plugin;
		this.loader = plugin.getClass().getClassLoader();
		this.path = packageBase.replace('.', '/');
	}

	/**
	 * Returns a list of loaded objects of the provided classType.
	 *
	 * @param classType Type of class to load
	 * @param parentClass Type of class that the class must extend. Use
	 *            {@code Object.class} for classes without a type.
	 * @return
	 */
	public List<T> load(final Class<?> classType, final Class<?> parentClass) {
		final ArrayList<T> loadables = new ArrayList<>();

		// Spigot sets each plugin's code source to its own JAR. A package directory
		// entry is optional, and form-decoding the URL would corrupt literal '+' signs.
		final var source = this.plugin.getClass().getProtectionDomain().getCodeSource();
		if (source == null || source.getLocation() == null) {
			this.plugin.getLogger().severe("Cannot locate plugin JAR for " + this.path);
			return loadables;
		}
		try (JarFile jar = new JarFile(new File(source.getLocation().toURI()))) {
			scan(jar, classType, parentClass, loadables);
		} catch (IOException | URISyntaxException | IllegalArgumentException e) {
			this.plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot scan plugin JAR for " + this.path, e);
		}
		return loadables;
	}

	private void scan(JarFile jar, Class<?> classType, Class<?> parentClass, List<T> loadables) {
		final Enumeration<JarEntry> entries = jar.entries();

		while (entries.hasMoreElements()) {

			final JarEntry entry = entries.nextElement();
			if (!entry.getName().endsWith(".class") || entry.getName().contains("$")) {
				continue;
			}

			final String className = entry.getName().replace('/', '.').substring(0, entry.getName().length() - 6);
			if (!className.startsWith(this.path.replace('/', '.'))) {
				continue;
			}

			Class<?> clazz = null;
			try {
				clazz = Class.forName(className, false, this.loader);

				if (!classType.isAssignableFrom(clazz) || clazz.isInterface() || Modifier.isAbstract(clazz.getModifiers())) {
					continue;
				}

				final ReflectionFactory rf = ReflectionFactory.getReflectionFactory();
				final Constructor<?> objDef = parentClass.getDeclaredConstructor();
				final Constructor<?> intConstr = rf.newConstructorForSerialization(clazz, objDef);
				final T loadable = (T) clazz.cast(intConstr.newInstance());

				if (loadable == null) {
					continue;
				}

				loadables.add(loadable);
				final AbilityLoadEvent<T> event = new AbilityLoadEvent<T>(this.plugin, loadable, jar);
				this.plugin.getServer().getPluginManager().callEvent(event);
			} catch (Exception | Error e) {
				if (clazz != null && classType.isAssignableFrom(clazz)) {
					this.plugin.getLogger().log(java.util.logging.Level.WARNING, "Failed to register ability " + className, e);
				}
			}
		}
	}

}
