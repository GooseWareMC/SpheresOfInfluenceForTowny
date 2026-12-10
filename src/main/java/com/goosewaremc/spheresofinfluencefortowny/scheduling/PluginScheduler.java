package com.goosewaremc.spheresofinfluencefortowny.scheduling;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Small wrapper over the Bukkit and Folia schedulers.
 *
 * On Folia, "main thread" work runs on the global region scheduler; otherwise on the Bukkit main thread.
 */
public final class PluginScheduler {

	private final Plugin plugin;
	private final boolean folia;

	public PluginScheduler(Plugin plugin) {
		this.plugin = plugin;
		this.folia = isFolia();
	}

	public static boolean isFolia() {
		try {
			Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}

	/** Run a task on the main (or Folia global region) thread, on the next tick. */
	public void runSync(Runnable runnable) {
		if (folia)
			Bukkit.getGlobalRegionScheduler().run(plugin, task -> runnable.run());
		else
			Bukkit.getScheduler().runTask(plugin, runnable);
	}
}
