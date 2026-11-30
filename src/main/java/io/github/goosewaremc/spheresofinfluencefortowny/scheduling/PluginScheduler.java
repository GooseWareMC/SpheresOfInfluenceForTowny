package io.github.goosewaremc.spheresofinfluencefortowny.scheduling;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Small wrapper over the Bukkit and Folia schedulers.
 *
 * On Folia, "main thread" work runs on the global region scheduler; otherwise on the Bukkit main thread.
 */
public final class PluginScheduler {

	/** Handle used to stop a repeating task. */
	public interface Task {
		void cancel();
	}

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

	/** Run a task off the main thread. */
	public void runAsync(Runnable runnable) {
		if (folia)
			Bukkit.getAsyncScheduler().runNow(plugin, task -> runnable.run());
		else
			Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable);
	}

	/** Run a task repeatedly on the main (or Folia global region) thread. */
	public Task runSyncRepeating(Runnable runnable, long delayTicks, long periodTicks) {
		long delay = Math.max(1L, delayTicks);
		long period = Math.max(1L, periodTicks);
		if (folia) {
			var handle = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> runnable.run(), delay, period);
			return handle::cancel;
		}
		var handle = Bukkit.getScheduler().runTaskTimer(plugin, runnable, delay, period);
		return handle::cancel;
	}
}
