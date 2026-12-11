package com.goosewaremc.spheresofinfluencefortowny;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.goosewaremc.spheresofinfluencefortowny.utils.DataUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.InfluenceCalculationUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.LoyaltyUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.SubversionUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.MessagingUtil;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.event.nation.NationLevelDecreaseEvent;
import com.palmergames.bukkit.towny.event.nation.NationLevelIncreaseEvent;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * Runs the hourly update: calculates nation influences, updates every town's loyalty points,
 * and stores the results in town and nation metadata via {@link DataUtils}.
 *
 * It runs on Towny's new hour, or when an admin uses /soia recalculate.
 */
public class InfluenceManager {

	private static final AtomicBoolean updateInProgress = new AtomicBoolean(false);
	/** Nation uuid -> nation level, as of the last update. */
	private static Map<UUID, Integer> nationLevelsFromLastUpdate = new HashMap<>();

	/**
	 * Calculate all nation influences, update town loyalties, and store the results in metadata.
	 * Runs entirely on the main thread (the global region thread on Folia).
	 *
	 * @param sender who to tell when it has finished, or null for nobody.
	 * @return false if an update was already in progress.
	 */
	public static boolean updateLoyalties(@Nullable CommandSender sender) {
		if (!updateInProgress.compareAndSet(false, true))
			return false;

		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		plugin.getScheduler().runSync(() -> {
			try {
				Map<UUID, Map<UUID, Double>> townInfluences = InfluenceCalculationUtils.calculate();
				saveLoyaltiesToMetadata(townInfluences);
				fireNationLevelChangeEventsIfRequired();
				if (sender != null)
					MessagingUtil.sendMsg(sender, Translatable.of("soia_msg_recalculation_finished"));
			} catch (Exception e) {
				plugin.getLogger().log(Level.SEVERE, "Problem updating town loyalties", e);
			} finally {
				updateInProgress.set(false);
			}
		});
		return true;
	}

	private static void saveLoyaltiesToMetadata(Map<UUID, Map<UUID, Double>> townInfluences) {
		double decayPercent = ConfigUtil.getLoyaltyDecayPercent();
		long cap = ConfigUtil.getLoyaltyCap();
		Map<UUID, Set<UUID>> nationSphereForeignTowns = new HashMap<>();

		for (Town town : new ArrayList<>(TownyUniverse.getInstance().getTowns())) {
			Map<UUID, Long> oldLoyalties = new HashMap<>();
			DataUtils.getNationLoyalties(town).forEach((nation, points) -> oldLoyalties.put(nation.getUUID(), points));
			Map<UUID, Long> loyalties = LoyaltyUtils.applyHourlyChange(oldLoyalties, townInfluences.getOrDefault(town.getUUID(), Map.of()), decayPercent, cap);

			UUID ownNationUUID = town.hasNation() ? town.getNationOrNull().getUUID() : null;
			UUID topNationUUID = LoyaltyUtils.getTopNation(loyalties, ownNationUUID);
			UUID overridingNationUUID = topNationUUID == null || topNationUUID.equals(ownNationUUID) ? null : topNationUUID;
			if (overridingNationUUID != null)
				nationSphereForeignTowns.computeIfAbsent(overridingNationUUID, k -> new HashSet<>()).add(town.getUUID());

			boolean changed = DataUtils.setNationLoyalties(town, loyalties);
			changed |= DataUtils.setOverridingNationUUID(town, overridingNationUUID);
			changed |= DataUtils.removeLegacyInfluences(town);
			changed |= SubversionUtils.maintainOccupation(town);
			if (changed)
				town.save();
		}

		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			Set<UUID> foreignTowns = nationSphereForeignTowns.getOrDefault(nation.getUUID(), Set.of());
			boolean changed = DataUtils.setSphereForeignTownUUIDs(nation, foreignTowns);

			// Store the sphere's town and resident counts, for the nation level.
			Set<Town> sphereTowns = DataUtils.getTownsInSphereOfInfluence(nation);
			int numResidents = sphereTowns.stream().mapToInt(Town::getNumResidents).sum();
			changed |= DataUtils.setNumTownsInSphereOfInfluence(nation, sphereTowns.size());
			changed |= DataUtils.setNumResidentsInSphereOfInfluence(nation, numResidents);

			if (changed)
				nation.save();
		}

		SpheresOfInfluenceForTowny.getPlugin().getLogger().info("Town loyalties updated.");
	}

	/**
	 * Compare each nation's level with its level at the last update,
	 * and fire Towny's level increase/decrease events for any which changed.
	 * Towny uses these events to refresh permissions for ranks which require a nation level.
	 *
	 * Nothing is fired on the first update after startup, as there are no previous levels to compare with.
	 */
	private static void fireNationLevelChangeEventsIfRequired() {
		Map<UUID, Integer> nationLevels = new HashMap<>();
		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			int level = nation.getLevelNumber();
			nationLevels.put(nation.getUUID(), level);

			Integer previousLevel = nationLevelsFromLastUpdate.get(nation.getUUID());
			if (previousLevel == null)
				continue;
			if (level > previousLevel)
				new NationLevelIncreaseEvent(nation).callEvent();
			else if (level < previousLevel)
				new NationLevelDecreaseEvent(nation).callEvent();
		}
		nationLevelsFromLastUpdate = nationLevels;
	}
}
