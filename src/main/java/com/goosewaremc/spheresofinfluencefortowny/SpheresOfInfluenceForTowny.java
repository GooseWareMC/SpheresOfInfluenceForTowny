package com.goosewaremc.spheresofinfluencefortowny;

import java.util.logging.Level;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import com.goosewaremc.spheresofinfluencefortowny.command.SoiaCommand;
import com.goosewaremc.spheresofinfluencefortowny.events.EventHandlers;
import com.goosewaremc.spheresofinfluencefortowny.scheduling.PluginScheduler;
import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.TranslationLoader;

public final class SpheresOfInfluenceForTowny extends JavaPlugin {

	private static final String REQUIRED_TOWNY_VERSION = "0.103.4.0";

	private PluginScheduler scheduler;

	public static SpheresOfInfluenceForTowny getPlugin() {
		return JavaPlugin.getPlugin(SpheresOfInfluenceForTowny.class);
	}

	@Override
	public void onEnable() {
		Plugin towny = getServer().getPluginManager().getPlugin("Towny");
		if (!(towny instanceof Towny townyPlugin) || !towny.isEnabled()) {
			disableWithError("Towny is not enabled.");
			return;
		}
		if (!Towny.isTownyVersionSupported(REQUIRED_TOWNY_VERSION)) {
			disableWithError("Towny " + towny.getDescription().getVersion() + " is too old; Towny " + REQUIRED_TOWNY_VERSION + " or newer is required.");
			return;
		}
		if (townyPlugin.isError()) {
			disableWithError("Towny is in safe mode.");
			return;
		}

		if (!loadConfigAndTranslations()) {
			disableWithError("Config or language files could not be loaded.");
			return;
		}

		scheduler = new PluginScheduler(this);
		getServer().getPluginManager().registerEvents(new EventHandlers(), this);

		PluginCommand adminCommand = getCommand("soia");
		if (adminCommand != null)
			adminCommand.setExecutor(new SoiaCommand());

		InfluenceManager.startInfluenceCalculationCycle();
	}

	@Override
	public void onDisable() {
		InfluenceManager.stopInfluenceCalculationCycle();
	}

	/**
	 * Reload config and language files, and restart the cycle so a new interval takes effect.
	 */
	public boolean reload() {
		if (!loadConfigAndTranslations())
			return false;
		InfluenceManager.startInfluenceCalculationCycle();
		return true;
	}

	private boolean loadConfigAndTranslations() {
		try {
			saveDefaultConfig();
			reloadConfig();
			ConfigUtil.loadConfig(getConfig(), getLogger());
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

	public PluginScheduler getScheduler() {
		return scheduler;
	}

	private void disableWithError(String error) {
		getLogger().severe(error + " Disabling.");
		getServer().getPluginManager().disablePlugin(this);
	}
}
