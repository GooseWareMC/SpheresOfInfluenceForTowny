package com.goosewaremc.spheresofinfluencefortowny;

import java.io.File;
import java.util.logging.Level;

import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import com.goosewaremc.spheresofinfluencefortowny.command.SoiCommand;
import com.goosewaremc.spheresofinfluencefortowny.command.SoiaCommand;
import com.goosewaremc.spheresofinfluencefortowny.events.EventHandlers;
import com.goosewaremc.spheresofinfluencefortowny.events.SiegeWarEventHandlers;
import com.goosewaremc.spheresofinfluencefortowny.events.TownyChatEventHandlers;
import com.goosewaremc.spheresofinfluencefortowny.scheduling.PluginScheduler;
import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.goosewaremc.spheresofinfluencefortowny.utils.TownyPermsUtil;
import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.TranslationLoader;

public final class SpheresOfInfluenceForTowny extends JavaPlugin {

	private static final String REQUIRED_TOWNY_VERSION = "0.103.3.0";

	private PluginScheduler scheduler;

	public static SpheresOfInfluenceForTowny getPlugin() {
		return JavaPlugin.getPlugin(SpheresOfInfluenceForTowny.class);
	}

	@Override
	public void onEnable() {
		// The plugin's folder is only created when the plugin first runs, so its absence means a fresh install.
		boolean freshInstall = !getDataFolder().exists();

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
		if (getServer().getPluginManager().isPluginEnabled("TownyChat"))
			getServer().getPluginManager().registerEvents(new TownyChatEventHandlers(), this);
		if (getServer().getPluginManager().isPluginEnabled("SiegeWar"))
			getServer().getPluginManager().registerEvents(new SiegeWarEventHandlers(), this);

		PluginCommand adminCommand = getCommand("soia");
		if (adminCommand != null)
			adminCommand.setExecutor(new SoiaCommand());
		PluginCommand playerCommand = getCommand("soi");
		if (playerCommand != null)
			playerCommand.setExecutor(new SoiCommand());

		if (freshInstall)
			TownyPermsUtil.addSubvertPermissionToNationLeaders(getLogger());
	}

	/**
	 * Reload config and language files.
	 */
	public boolean reload() {
		return loadConfigAndTranslations();
	}

	private boolean loadConfigAndTranslations() {
		try {
			saveDefaultConfig();
			// Unlike reloadConfig(), this throws if the file is broken, instead of carrying on with the defaults.
			YamlConfiguration config = new YamlConfiguration();
			config.load(new File(getDataFolder(), "config.yml"));
			ConfigUtil.loadConfig(config, getLogger());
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
