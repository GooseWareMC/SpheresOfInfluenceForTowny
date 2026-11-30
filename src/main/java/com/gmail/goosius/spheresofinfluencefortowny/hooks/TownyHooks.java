package com.gmail.goosius.spheresofinfluencefortowny.hooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import com.gmail.goosius.spheresofinfluencefortowny.SphereManager;
import com.gmail.goosius.spheresofinfluencefortowny.influence.SphereMath;
import com.palmergames.bukkit.towny.TownyFormatter;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.event.nation.DisplayedNationsListSortEvent;
import com.palmergames.bukkit.towny.event.nation.NationCalculateNationLevelNumberEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumOnlinePlayersCalculationEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumResidentsCalculationEvent;
import com.palmergames.bukkit.towny.event.nation.NationListDisplayedNumTownsCalculationEvent;
import com.palmergames.bukkit.towny.event.statusscreen.NationStatusScreenEvent;
import com.palmergames.bukkit.towny.event.statusscreen.TownStatusScreenEvent;
import com.palmergames.bukkit.towny.event.town.TownMapBorderColourNationalCalculationEvent;
import com.palmergames.bukkit.towny.event.town.TownMapColourNationalCalculationEvent;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;
import com.palmergames.bukkit.towny.utils.TownyComponents;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * Applies sphere-of-influence overrides to Towny.
 *
 * Nothing here recalculates influence: all data is read from the cached metadata
 * via {@link SphereManager}.
 */
public class TownyHooks implements Listener {

	private static final String TOWN_SCREEN_KEY = "soi_town_influences";
	private static final String NATION_SCREEN_KEY = "soi_nation_sphere";

	/*
	 * 1: The nation fill map colour of a town comes from the overriding nation.
	 */
	@EventHandler
	public void onTownMapColourNationalCalculation(TownMapColourNationalCalculationEvent event) {
		Nation overridingNation = SphereManager.getOverridingNation(event.getTown());
		if (overridingNation == null)
			return;
		event.setMapColorHexCode(overridingNation.getMapColorHexCode());
	}

	/*
	 * 2: The nation border map colour of a town comes from the overriding nation.
	 */
	@EventHandler
	public void onTownMapBorderColourNationalCalculation(TownMapBorderColourNationalCalculationEvent event) {
		Nation overridingNation = SphereManager.getOverridingNation(event.getTown());
		if (overridingNation == null)
			return;
		event.setMapBorderColorHexCode(overridingNation.getMapBorderColorHexCode());
	}

	/*
	 * 3: The resident count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumResidents(NationListDisplayedNumResidentsCalculationEvent event) {
		event.setDisplayedValue(SphereManager.getSphereResidentCount(event.getNation()));
	}

	/*
	 * 4: The town count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumTowns(NationListDisplayedNumTownsCalculationEvent event) {
		event.setDisplayedValue(SphereManager.getSphereTowns(event.getNation()).size());
	}

	/*
	 * 5: The online resident count shown in /n list comes from the sphere of influence.
	 */
	@EventHandler
	public void onNationListDisplayedNumOnlinePlayers(NationListDisplayedNumOnlinePlayersCalculationEvent event) {
		event.setDisplayedValue(SphereManager.getSphereOnlineResidentCount(event.getNation()));
	}

	/*
	 * Re-sort /n list by the displayed (sphere-of-influence) values, for the sort types whose values
	 * are overridden above. Otherwise Towny would sort by the raw values, and the list would look out of order.
	 * Each nation's value is computed once; the sort is stable, so ties keep Towny's order.
	 */
	@EventHandler
	public void onDisplayedNationsListSort(DisplayedNationsListSortEvent event) {
		ToIntFunction<Nation> displayedValue = switch (event.getComparatorType()) {
			case RESIDENTS -> SphereManager::getSphereResidentCount;
			case TOWNS -> nation -> SphereManager.getSphereTowns(nation).size();
			case ONLINE -> SphereManager::getSphereOnlineResidentCount;
			default -> null;
		};
		if (displayedValue == null)
			return;

		event.setNations(SphereMath.sortByValueDescending(event.getNations(), displayedValue));
	}

	/*
	 * 6: The nation level includes outside towns in the nation's sphere of influence,
	 * and excludes the nation's own towns which are in the sphere of other nations.
	 *
	 * The event's modifier may be hypothetical (e.g. "what level would we be with N residents?"),
	 * so rather than replacing it, it is adjusted by the difference between the nation's
	 * sphere-of-influence value and its raw value.
	 */
	@EventHandler
	public void onNationCalculateNationLevelNumber(NationCalculateNationLevelNumberEvent event) {
		Nation nation = event.getNation();
		if (nation.getManualNationLevel() >= 0)
			return; // Admin-set levels are left alone.

		int rawValue = TownySettings.getNationLevelModifier(nation);
		int sphereValue = TownySettings.isNationLevelDeterminedByTownCount()
				? SphereManager.getSphereTowns(nation).size()
				: SphereManager.getSphereResidentCount(nation);
		if (sphereValue == rawValue)
			return;

		int adjustedModifier = SphereMath.adjustNationLevelModifier(event.getModifier(), rawValue, sphereValue);
		event.setNationLevelNumber(TownySettings.getNationLevelFromGivenInt(adjustedModifier));
	}

	/*
	 * The two hovers below are styled entirely by Towny's own public formatter
	 * (TownyFormatter / TownyComponents), so they always match Towny's status screens,
	 * including any status_format_* colours a server has customised.
	 */

	/*
	 * Town screen: a "[Nation Influences]" entry whose hover lists every influence, strongest first
	 * (or "None").
	 */
	@EventHandler
	public void onTownStatusScreen(TownStatusScreenEvent event) {
		CommandSender viewer = event.getCommandSender();
		List<String> lines = new ArrayList<>();
		for (Map.Entry<Nation, Integer> influence : SphereManager.getNationInfluences(event.getTown())) {
			String nationName = MiniMessage.miniMessage().escapeTags(influence.getKey().getName().replace('_', ' '));
			lines.add(TownyFormatter.colourKeyValue(nationName, String.valueOf(influence.getValue())));
		}
		if (lines.isEmpty())
			lines.add(TownyFormatter.colourKey(translate(viewer, "soi_town_influence_none")));

		event.getStatusScreen().addComponentOf(TOWN_SCREEN_KEY, hoverable(translate(viewer, "soi_town_influence_label"), lines));
	}

	/*
	 * Nation screen: a "[Sphere Of Influence]" entry whose hover gives the number of
	 * the nation's own towns, and of foreign towns, in its sphere.
	 */
	@EventHandler
	public void onNationStatusScreen(NationStatusScreenEvent event) {
		Nation nation = event.getNation();
		Set<Town> sphere = SphereManager.getSphereTowns(nation);
		long ownTowns = sphere.stream().filter(nation::hasTown).count();
		long foreignTowns = sphere.size() - ownTowns;

		CommandSender viewer = event.getCommandSender();
		List<String> lines = List.of(
				TownyFormatter.colourKeyValue(translate(viewer, "soi_nation_sphere_own_towns"), String.valueOf(ownTowns)),
				TownyFormatter.colourKeyValue(translate(viewer, "soi_nation_sphere_foreign_towns"), String.valueOf(foreignTowns)));
		event.getStatusScreen().addComponentOf(NATION_SCREEN_KEY, hoverable(translate(viewer, "soi_nation_sphere_label"), lines));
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
