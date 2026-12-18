package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.UUID;

import com.palmergames.bukkit.towny.Towny;
import com.palmergames.bukkit.towny.exceptions.AlreadyRegisteredException;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * Subverting towns, and the occupation which follows.
 *
 * A subverted town is moved into the subverting nation and marked as occupied, using Towny's conquered flag.
 * It keeps its home nation (the nation it belonged to before it was first subverted) for chat and display.
 * The occupation ends when the town leaves the occupying nation, by any means,
 * when its home nation subverts it back, when it becomes its nation's capital, or when an admin frees it.
 */
public final class SubversionUtils {

	/** Lets a nation member subvert towns for their nation. */
	public static final String SUBVERT_PERMISSION = "spheresofinfluencefortowny.command.subvert";

	/**
	 * Towny counts this down by 1 every day, and frees the town when it runs out.
	 * It is topped up every hour, so it never runs out while the town is occupied.
	 */
	private static final int OCCUPATION_CONQUERED_DAYS = 1000;

	private SubversionUtils() {}

	/**
	 * @return the nation's exact share of the town's loyalty points, from 0 to 100.
	 */
	public static double getLoyaltySharePercent(Town town, Nation nation) {
		return LoyaltyUtils.getSharePercent(DataUtils.getNationLoyalties(town), nation);
	}

	/**
	 * @return true if the nation's share of the town's loyalty has reached the subversion threshold.
	 */
	public static boolean hasReachedSubversionThreshold(Town town, Nation nation) {
		return getLoyaltySharePercent(town, nation) >= ConfigUtil.getSubversionThreshold();
	}

	/**
	 * Move the town into the subverting nation. If that is the town's home nation, the occupation ends;
	 * otherwise the town becomes occupied. Checks such as the loyalty threshold must be done by the caller.
	 */
	public static void subvertTown(Town town, Nation subvertingNation) {
		Nation previousNation = town.getNationOrNull();
		// An occupied town keeps the home nation it had before it was first subverted.
		UUID homeNationUUID = DataUtils.hasOccupationData(town) ? DataUtils.getHomeNationUUID(town)
				: previousNation == null ? null : previousNation.getUUID();
		boolean returningHome = subvertingNation.getUUID().equals(homeNationUUID);

		if (previousNation != null) {
			town.removeNation(); // This also ends any occupation, via the NationRemoveTownEvent.
			Towny.getPlugin().resetCache();
		}
		try {
			town.setNation(subvertingNation);
		} catch (AlreadyRegisteredException e) {
			throw new IllegalStateException("Town " + town.getName() + " still has a nation after being removed from it", e);
		}

		if (returningHome) {
			DataUtils.removeOccupation(town);
			town.setConquered(false);
			town.setConqueredDays(0);
		} else {
			DataUtils.setOccupation(town, homeNationUUID);
			town.setConquered(true);
			town.setConqueredDays(OCCUPATION_CONQUERED_DAYS);
		}
		town.save();
		subvertingNation.save();
		if (previousNation != null)
			previousNation.save();

		String townName = town.getName().replace('_', ' ');
		String nationName = subvertingNation.getName().replace('_', ' ');
		Translatable message = returningHome
				? Translatable.of("soi_msg_town_returned_home", townName, nationName)
				: Translatable.of("soi_msg_town_subverted", townName, nationName);
		MessagingUtil.sendGlobalMsg(message);
	}

	/**
	 * Called hourly. Keeps Towny's daily countdown from freeing an occupied town,
	 * and ends the occupation of towns which are no longer in a nation, no longer conquered, or now a capital.
	 *
	 * @return true if the town changed.
	 */
	public static boolean maintainOccupation(Town town) {
		if (!DataUtils.hasOccupationData(town))
			return false;
		if (town.isCapital()) {
			town.setConquered(false);
			town.setConqueredDays(0);
		}
		if (!town.hasNation() || !town.isConquered()) {
			DataUtils.removeOccupation(town);
			return true;
		}
		if (town.getConqueredDays() == OCCUPATION_CONQUERED_DAYS)
			return false;
		town.setConqueredDays(OCCUPATION_CONQUERED_DAYS);
		return true;
	}
}
