package io.github.goosewaremc.spheresofinfluencefortowny;

import java.util.logging.Level;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.goosewaremc.spheresofinfluencefortowny.command.SoiaCommand;
import io.github.goosewaremc.spheresofinfluencefortowny.config.InfluenceConfig;
import io.github.goosewaremc.spheresofinfluencefortowny.hooks.TownyHooks;
import io.github.goosewaremc.spheresofinfluencefortowny.scheduling.PluginScheduler;
import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.TranslationLoader;

public final class SpheresOfInfluenceForTowny extends JavaPlugin {

	/**
	 * Newest Towny API class this plugin relies on (the national map border colour event).
	 * If it is missing, the installed Towny is too old.
	 */
	private static final String NEWEST_REQUIRED_TOWNY_CLASS =
			"com.palmergames.bukkit.towny.event.town.TownMapBorderColourNationalCalculationEvent";

	private PluginScheduler scheduler;
	private volatile InfluenceConfig influenceConfig = InfluenceConfig.DEFAULTS;

	public static SpheresOfInfluenceForTowny getPlugin() {
		return JavaPlugin.getPlugin(SpheresOfInfluenceForTowny.class);
	}

	@Override
	public void onEnable() {
		String problem = findStartupProblem();
		if (problem != null) {
			getLogger().severe(problem + " Disabling.");
			getServer().getPluginManager().disablePlugin(this);
			return;
		}

		scheduler = new PluginScheduler(this);
		getServer().getPluginManager().registerEvents(new TownyHooks(), this);

		PluginCommand adminCommand = getCommand("soia");
		if (adminCommand != null)
			adminCommand.setExecutor(new SoiaCommand());

		SphereManager.startCycle();
	}

	@Override
	public void onDisable() {
		SphereManager.stopCycle();
	}

	/**
	 * Reload config and language files, and restart the cycle so a new interval takes effect.
	 */
	public boolean reload() {
		if (!loadConfigAndTranslations())
			return false;
		SphereManager.startCycle();
		return true;
	}

	private boolean loadConfigAndTranslations() {
		try {
			saveDefaultConfig();
			reloadConfig();
			InfluenceConfig loaded = InfluenceConfig.read(getConfig());
			loaded.problems().forEach(problem -> getLogger().warning(problem));
			influenceConfig = loaded;
		} catch (Exception e) {
			getLogger().log(Level.SEVERE, "Could not load config.yml", e);
			return false;
		}

		try {
			TranslationLoader loader = new TranslationLoader(this);
			loader.load();
			TownyAPI.getInstance().addTranslations(this, loader.getTranslations());
		} catch (Exception e) {
			getLogger().log(Level.SEVERE, "Could not load language files", e);
			return false;
		}
		return true;
	}

	public InfluenceConfig getInfluenceConfig() {
		return influenceConfig;
	}

	public PluginScheduler getScheduler() {
		return scheduler;
	}

	/**
	 * @return a description of why the plugin cannot run, or null if it can.
	 */
	private String findStartupProblem() {
		Plugin towny = getServer().getPluginManager().getPlugin("Towny");
		if (!(towny instanceof Towny townyPlugin) || !towny.isEnabled())
			return "Towny is not enabled.";
		if (!classExists(NEWEST_REQUIRED_TOWNY_CLASS))
			return "Towny " + towny.getDescription().getVersion() + " has no nation map border colours; Towny 0.103.3.0 or newer, with nation map border colours, is required.";
		if (townyPlugin.isError())
			return "Towny is in safe mode.";
		if (!loadConfigAndTranslations())
			return "Config or language files could not be loaded.";
		return null;
	}

	private static boolean classExists(String name) {
		try {
			Class.forName(name, false, SpheresOfInfluenceForTowny.class.getClassLoader());
			return true;
		} catch (ClassNotFoundException | LinkageError e) {
			return false;
		}
	}
}
