package com.goosewaremc.spheresofinfluencefortowny.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import com.goosewaremc.spheresofinfluencefortowny.InfluenceManager;
import com.goosewaremc.spheresofinfluencefortowny.SpheresOfInfluenceForTowny;
import com.goosewaremc.spheresofinfluencefortowny.utils.DataUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.LoyaltyUtils;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.event.TranslationLoadEvent;
import com.palmergames.bukkit.towny.event.nation.DisplayedNationsListSortEvent;
import com.palmergames.bukkit.towny.event.nation.NationCalculateNationLevelNumberEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumOnlinePlayersCalculationEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumResidentsCalculationEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumTownsCalculationEvent;
import com.palmergames.bukkit.towny.event.statusscreen.NationStatusScreenEvent;
import com.palmergames.bukkit.towny.event.statusscreen.TownStatusScreenEvent;
import com.palmergames.bukkit.towny.event.time.NewHourEvent;
import com.palmergames.bukkit.towny.event.town.TownMapColourNationalCalculationEvent;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;
import com.palmergames.bukkit.towny.object.TranslationLoader;
import com.palmergames.bukkit.towny.utils.TownyComponents;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * Applies sphere-of-influence overrides to Towny.
 *
 * Apart from starting the hourly update, nothing here recalculates anything:
 * all data is read from the stored metadata via {@link DataUtils}.
 */
public class EventHandlers implements Listener {

	/*
	 * When Towny reloads its language strings, it drops every plugin's strings,
	 * so add this plugin's strings again.
	 */
	@EventHandler
	public void onTranslationLoad(TranslationLoadEvent event) {
		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		try {
			TranslationLoader loader = new TranslationLoader(plugin);
			loader.load();
			loader.getTranslations().forEach((locale, strings) -> strings.forEach((key, value) -> event.addTranslation(locale, key, value)));
		} catch (Exception e) {
			plugin.getLogger().log(Level.SEVERE, "Could not reload language files", e);
		}
	}

	/*
	 * Every new hour, update town loyalties.
	 */
	@EventHandler
	public void onNewHour(NewHourEvent event) {
		InfluenceManager.updateLoyalties(null);
	}

	/*
	 * The nation fill map colour of a town comes from the overriding nation.
	 */
	@EventHandler
	public void onTownMapColourNationalCalculation(TownMapColourNationalCalculationEvent event) {
		Nation overridingNation = DataUtils.getOverridingNation(event.getTown());
		if (overridingNation == null)
			return;
		event.setMapColorHexCode(overridingNation.getMapColorHexCode());
	}

	/*
	 * The resident count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumResidents(NationListDisplayedNumResidentsCalculationEvent event) {
		event.setDisplayedValue(DataUtils.getNumResidentsInSphereOfInfluence(event.getNation()));
	}

	/*
	 * The town count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumTowns(NationListDisplayedNumTownsCalculationEvent event) {
		event.setDisplayedValue(DataUtils.getNumTownsInSphereOfInfluence(event.getNation()));
	}

	/*
	 * The online resident count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumOnlinePlayers(NationListDisplayedNumOnlinePlayersCalculationEvent event) {
		event.setDisplayedValue(DataUtils.getNumOnlinePlayersInSphereOfInfluence(event.getNation()));
	}

	/*
	 * Re-sort the displayed /n list by the sphere-of-influence values.
	 * Otherwise, Towny would sort by the raw values, and the list would look out of order.
	 */
	@EventHandler
	public void onDisplayedNationsListSort(DisplayedNationsListSortEvent event) {
		List<Nation> nations = new ArrayList<>(event.getNations());
		switch (event.getComparatorType()) {
			case RESIDENTS -> {
				// Highest first
				nations.sort((a, b) -> Integer.compare(DataUtils.getNumResidentsInSphereOfInfluence(b), DataUtils.getNumResidentsInSphereOfInfluence(a)));
			}
			case TOWNS -> {
				// Highest first
				nations.sort((a, b) -> Integer.compare(DataUtils.getNumTownsInSphereOfInfluence(b), DataUtils.getNumTownsInSphereOfInfluence(a)));
			}
			case ONLINE -> {
				// Highest first
				nations.sort((a, b) -> Integer.compare(DataUtils.getNumOnlinePlayersInSphereOfInfluence(b), DataUtils.getNumOnlinePlayersInSphereOfInfluence(a)));
			}
			default -> {
				return; // Towny's own sort is correct for other types.
			}
		}
		event.setNations(nations);
	}

	/*
	 * The nation level counts the towns or residents in the nation's sphere of influence,
	 * instead of the nation's own towns or residents.
	 */
	@EventHandler
	public void onNationCalculateNationLevelNumber(NationCalculateNationLevelNumberEvent event) {
		Nation nation = event.getNation();
		if (nation.getManualNationLevel() >= 0)
			return; // Admin-set levels are left alone.

		// The event.getModifier()) field, which supplies a count is ignored,
		// because it was based on raw nation data, rather than spheres of influence,
		// so it cannot be relied on in this plugin.
		// The counts are stored at each hourly update, as this event fires very often.
		int count;
		if (TownySettings.isNationLevelDeterminedByTownCount())
			count = DataUtils.getNumTownsInSphereOfInfluence(nation);
		else
			count = DataUtils.getNumResidentsInSphereOfInfluence(nation);

		event.setNationLevelNumber(TownySettings.getNationLevelFromGivenInt(count));
	}

	/*
	 * The two hovers below are styled entirely by Towny's own public formatter
	 * (TownyFormatter / TownyComponents), so they always match Towny's status screens,
	 * including any status_format_* colours a server has customised.
	 */

	/*
	 * Town screen: a "[Loyalties]" entry whose hover lists the town's loyalty to each nation
	 * as a percentage, highest first (or "None").
	 */
	@EventHandler
	public void onTownStatusScreen(TownStatusScreenEvent event) {
		CommandSender viewer = event.getCommandSender();
		List<String> lines = new ArrayList<>();
		for (Map.Entry<Nation, String> loyalty : LoyaltyUtils.toDisplayPercentages(DataUtils.getNationLoyalties(event.getTown())).entrySet()) {
			String nationName = MiniMessage.miniMessage().escapeTags(loyalty.getKey().getName().replace('_', ' '));
			lines.add(TownyFormatter.colourKeyValue(nationName, MiniMessage.miniMessage().escapeTags(loyalty.getValue())));
		}
		if (lines.isEmpty())
			lines.add(TownyFormatter.colourKey(translate(viewer, "soi_town_loyalties_none")));

		event.getStatusScreen().addComponentOf("soi_town_loyalties", hoverable(translate(viewer, "soi_town_loyalties_label"), lines));
	}

	/*
	 * Nation screen: a "[Sphere Of Influence]" entry whose hover gives the number of
	 * the nation's own towns, and of foreign towns, in its sphere.
	 */
	@EventHandler
	public void onNationStatusScreen(NationStatusScreenEvent event) {
		Nation nation = event.getNation();
		int foreignTowns = DataUtils.getNumForeignTownsInSphereOfInfluence(nation);
		int ownTowns = DataUtils.getNumTownsInSphereOfInfluence(nation) - foreignTowns;

		CommandSender viewer = event.getCommandSender();
		List<String> lines = List.of(
				TownyFormatter.colourKeyValue(translate(viewer, "soi_nation_sphere_own_towns"), String.valueOf(ownTowns)),
				TownyFormatter.colourKeyValue(translate(viewer, "soi_nation_sphere_foreign_towns"), String.valueOf(foreignTowns)));
		event.getStatusScreen().addComponentOf("soi_nation_sphere", hoverable(translate(viewer, "soi_nation_sphere_label"), lines));
	}

	/** A Towny-styled "[label]" which shows the given lines, one per row, when hovered. */
	private static Component hoverable(String label, List<String> lines) {
		Component tooltip = Component.join(JoinConfiguration.newlines(), lines.stream().map(TownyComponents::miniMessage).toList());
		return TownyComponents.miniMessage(TownyFormatter.colourHoverKey(label)).hoverEvent(HoverEvent.showText(tooltip));
	}

	/** Plain text from the language file, in the viewer's language. */
	private static String translate(CommandSender viewer, String key) {
		return Translatable.of(key).forLocale(viewer);
	}
}
