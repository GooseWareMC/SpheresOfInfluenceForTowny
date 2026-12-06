package com.goosewaremc.spheresofinfluencefortowny;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

import com.goosewaremc.spheresofinfluencefortowny.utils.InfluenceCalculationUtils;
import com.goosewaremc.spheresofinfluencefortowny.utils.InfluenceCalculationUtils.ResultOfInfluenceCalculation;
import com.goosewaremc.spheresofinfluencefortowny.scheduling.PluginScheduler;
import com.goosewaremc.spheresofinfluencefortowny.utils.ConfigUtil;
import com.goosewaremc.spheresofinfluencefortowny.utils.DataUtils;
import com.palmergames.bukkit.towny.TownyMessaging;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.event.nation.NationLevelDecreaseEvent;
import com.palmergames.bukkit.towny.event.nation.NationLevelIncreaseEvent;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.Translatable;

/**
 * Runs the influence calculation cycle, typically once every couple of minutes (configurable),
 * and stores the results in town and nation metadata via {@link DataUtils}.
 */
public class InfluenceManager {

	private static final AtomicBoolean influenceCalculationInProgress = new AtomicBoolean(false);
	private static PluginScheduler.Task influenceCalculationTask;
	/** Nation uuid -> nation level, as of the last recalculation cycle. */
	private static Map<UUID, Integer> nationLevelsFromLastCycle = new HashMap<>();

	public static void startInfluenceCalculationCycle() {
		stopInfluenceCalculationCycle();
		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		long periodTicks = ConfigUtil.getCycleIntervalMinutes() * 60L * 20L;
		long initialDelayTicks = 20L * 30; // Give the server and other plugins time to finish starting up.
		influenceCalculationTask = plugin.getScheduler().runSyncRepeating(() -> calculateInfluences(null), initialDelayTicks, periodTicks);
	}
	public static void stopInfluenceCalculationCycle() {
		if (influenceCalculationTask != null) {
			influenceCalculationTask.cancel();
			influenceCalculationTask = null;
		}
	}

	/**
	 * Calculate all nation influences, and store the results in metadata.
	 * Runs entirely on the main thread (the global region thread on Folia).
	 *
	 * @param sender who to tell when it has finished, or null for nobody.
	 * @return false if a recalculation was already in progress.
	 */
	public static boolean calculateInfluences(@Nullable CommandSender sender) {
		if (!influenceCalculationInProgress.compareAndSet(false, true))
			return false;

		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		plugin.getScheduler().runSync(() -> {
			try {
				ResultOfInfluenceCalculation result = InfluenceCalculationUtils.calculate();
				saveInfluencesToMetadata(result);
				fireNationLevelChangeEventsIfRequired();
				if (sender != null)
					TownyMessaging.sendMsg(sender, Translatable.of("soia_msg_recalculation_finished"));
			} catch (Exception e) {
				plugin.getLogger().log(Level.SEVERE, "Problem calculating nation influences", e);
			} finally {
				influenceCalculationInProgress.set(false);
			}
		});
		return true;
	}

	private static void saveInfluencesToMetadata(ResultOfInfluenceCalculation resultOfInfluenceCalculation) {
		int townsSaved = 0;
		for (Town town : new ArrayList<>(TownyUniverse.getInstance().getTowns())) {
			Map<UUID, Integer> influences = resultOfInfluenceCalculation.townInfluences().getOrDefault(town.getUUID(), Map.of());
			boolean changed = DataUtils.setNationInfluences(town, influences);
			changed |= DataUtils.setOverridingNationUUID(town, resultOfInfluenceCalculation.overridingNations().get(town.getUUID()));
			if (changed) {
				town.save();
				townsSaved++;
			}
		}

		int nationsSaved = 0;
		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			Set<UUID> foreignTowns = resultOfInfluenceCalculation.nationSphereForeignTowns().getOrDefault(nation.getUUID(), Set.of());
			boolean changed = DataUtils.setSphereForeignTownUUIDs(nation, foreignTowns);

			// Store the sphere's town and resident counts, for the nation level.
			Set<Town> sphereTowns = DataUtils.getTownsInSphereOfInfluence(nation);
			int numResidents = sphereTowns.stream().mapToInt(Town::getNumResidents).sum();
			changed |= DataUtils.setNumTownsInSphereOfInfluence(nation, sphereTowns.size());
			changed |= DataUtils.setNumResidentsInSphereOfInfluence(nation, numResidents);

			if (changed) {
				nation.save();
				nationsSaved++;
			}
		}

		if (townsSaved > 0 || nationsSaved > 0)
			SpheresOfInfluenceForTowny.getPlugin().getLogger().info("Nation influences recalculated. Updated " + townsSaved + " towns and " + nationsSaved + " nations.");
	}

	/**
	 * Compare each nation's level with its level at the last recalculation cycle,
	 * and fire Towny's level increase/decrease events for any which changed.
	 * Towny uses these events to refresh permissions for ranks which require a nation level.
	 *
	 * Nothing is fired on the first cycle after startup, as there are no previous levels to compare with.
	 */
	private static void fireNationLevelChangeEventsIfRequired() {
		Map<UUID, Integer> nationLevels = new HashMap<>();
		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			int level = nation.getLevelNumber();
			nationLevels.put(nation.getUUID(), level);

			Integer previousLevel = nationLevelsFromLastCycle.get(nation.getUUID());
			if (previousLevel == null)
				continue;
			if (level > previousLevel)
				new NationLevelIncreaseEvent(nation).callEvent();
			else if (level < previousLevel)
				new NationLevelDecreaseEvent(nation).callEvent();
		}
		nationLevelsFromLastCycle = nationLevels;
	}
}
