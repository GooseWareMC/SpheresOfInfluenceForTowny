package com.gmail.goosius.spheresofinfluencefortowny;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.NationSnapshot;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.Result;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.TownSnapshot;
import com.gmail.goosius.spheresofinfluencefortowny.influence.NationInfluence;
import com.gmail.goosius.spheresofinfluencefortowny.scheduling.PluginScheduler;
import com.gmail.goosius.spheresofinfluencefortowny.storage.InfluenceStore;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;

/**
 * Runs the sphere-of-influence cycle, and gives read access to the cached results.
 *
 * Recalculation happens only once per cycle. The results are stored in town and nation metadata,
 * and everything else (map colours, /n list, nation levels, status screens) just reads that metadata.
 *
 * Because the cache can briefly disagree with live Towny data (towns deleted, joining or leaving nations,
 * nations deleted...), every read here is validated against the live data before it is used.
 */
public class SphereManager {

	private static final AtomicBoolean recalculationInProgress = new AtomicBoolean(false);
	private static PluginScheduler.Task cycleTask;

	/*
	 * Cycle
	 */

	public static void startCycle() {
		stopCycle();
		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		long periodTicks = plugin.getInfluenceConfig().cycleIntervalMinutes() * 60L * 20L;
		long initialDelayTicks = 20L * 30; // Give the server and other plugins time to finish starting up.
		cycleTask = plugin.getScheduler().runSyncRepeating(SphereManager::recalculate, initialDelayTicks, periodTicks);
	}

	public static void stopCycle() {
		if (cycleTask != null) {
			cycleTask.cancel();
			cycleTask = null;
		}
	}

	/**
	 * Recalculate all nation influences, and store the results in metadata.
	 *
	 * Snapshots Towny data on the main/global thread, calculates asynchronously,
	 * then applies the results back on the main/global thread.
	 *
	 * @return false if a recalculation was already in progress.
	 */
	public static boolean recalculate() {
		if (!recalculationInProgress.compareAndSet(false, true))
			return false;

		SpheresOfInfluenceForTowny plugin = SpheresOfInfluenceForTowny.getPlugin();
		plugin.getScheduler().runSync(() -> {
			final InfluenceCalculator calculator;
			try {
				calculator = createCalculatorFromSnapshot();
			} catch (Exception e) {
				recalculationInProgress.set(false);
				plugin.getLogger().log(Level.SEVERE, "Problem snapshotting Towny data for influence calculation", e);
				return;
			}

			plugin.getScheduler().runAsync(() -> {
				final Result result;
				try {
					result = calculator.calculate();
				} catch (Exception e) {
					recalculationInProgress.set(false);
					plugin.getLogger().log(Level.SEVERE, "Problem calculating nation influences", e);
					return;
				}

				plugin.getScheduler().runSync(() -> {
					try {
						applyResult(result);
					} catch (Exception e) {
						plugin.getLogger().log(Level.SEVERE, "Problem storing nation influences", e);
					} finally {
						recalculationInProgress.set(false);
					}
				});
			});
		});
		return true;
	}

	private static InfluenceCalculator createCalculatorFromSnapshot() {

		double cellSize = TownySettings.getTownBlockSize();
		List<TownSnapshot> towns = new ArrayList<>();
		Map<UUID, Integer> nationResidents = new HashMap<>();
		Map<UUID, Integer> nationClaims = new HashMap<>();

		for (Town town : new ArrayList<>(TownyUniverse.getInstance().getTowns())) {
			Nation nation = town.getNationOrNull();
			UUID nationUUID = nation == null ? null : nation.getUUID();
			int residents = town.getNumResidents();
			int claims = town.getNumTownBlocks();

			String world = null;
			double x = 0, z = 0;
			TownBlock homeBlock = town.getHomeBlockOrNull();
			if (homeBlock != null) {
				WorldCoord coord = homeBlock.getWorldCoord();
				world = coord.getWorldName();
				x = coord.getX() * cellSize + cellSize / 2.0;
				z = coord.getZ() * cellSize + cellSize / 2.0;
			}

			towns.add(new TownSnapshot(town.getUUID(), world, x, z, nationUUID, residents, claims,
					nation != null && town.isCapital(), town.isNeutral()));

			if (nationUUID != null) {
				nationResidents.merge(nationUUID, residents, Integer::sum);
				nationClaims.merge(nationUUID, claims, Integer::sum);
			}
		}

		Map<UUID, NationSnapshot> nations = new HashMap<>();
		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			UUID uuid = nation.getUUID();
			nations.put(uuid, new NationSnapshot(uuid,
					nationResidents.getOrDefault(uuid, 0),
					nationClaims.getOrDefault(uuid, 0),
					nation.getAllies().stream().map(Nation::getUUID).collect(Collectors.toUnmodifiableSet()),
					nation.getEnemies().stream().map(Nation::getUUID).collect(Collectors.toUnmodifiableSet())));
		}

		return new InfluenceCalculator(SpheresOfInfluenceForTowny.getPlugin().getInfluenceConfig().toParams(), towns, nations);
	}

	private static void applyResult(Result result) {
		int townsSaved = 0;
		for (Town town : new ArrayList<>(TownyUniverse.getInstance().getTowns())) {
			List<NationInfluence> influences = result.townInfluences().getOrDefault(town.getUUID(), List.of());
			boolean changed = InfluenceStore.setNationInfluences(town, influences);
			changed |= InfluenceStore.setOverridingNationUUID(town, result.overridingNations().get(town.getUUID()));
			if (changed) {
				town.save();
				townsSaved++;
			}
		}

		int nationsSaved = 0;
		for (Nation nation : new ArrayList<>(TownyUniverse.getInstance().getNations())) {
			Set<UUID> extraTowns = result.nationExtraSphereTowns().getOrDefault(nation.getUUID(), Set.of());
			if (InfluenceStore.setExtraSphereTownUUIDs(nation, extraTowns)) {
				nation.save();
				nationsSaved++;
			}
		}

		if (townsSaved > 0 || nationsSaved > 0)
			SpheresOfInfluenceForTowny.getPlugin().getLogger().info("Nation influences recalculated. Updated " + townsSaved + " towns and " + nationsSaved + " nations.");
	}

	public static boolean isRecalculationInProgress() {
		return recalculationInProgress.get();
	}

	/*
	 * Cached data reads (safe to call from event handlers, on any thread)
	 */

	/**
	 * Get the nation whose sphere of influence the town is in,
	 * if that is not the town's own nation.
	 *
	 * @return the overriding nation, or null if the town is not overridden.
	 */
	@Nullable
	public static Nation getOverridingNation(Town town) {
		UUID uuid = InfluenceStore.getOverridingNationUUID(town);
		if (uuid == null)
			return null;
		Nation overridingNation = TownyUniverse.getInstance().getNation(uuid);
		if (overridingNation == null)
			return null; // Nation deleted since the last cycle.
		if (overridingNation.equals(town.getNationOrNull()))
			return null; // Town joined the overriding nation since the last cycle.
		return overridingNation;
	}

	/**
	 * Get the towns in the sphere of influence of a nation:
	 * its own towns which are not in the sphere of another nation,
	 * plus outside towns which are in its sphere.
	 */
	public static Set<Town> getSphereTowns(Nation nation) {
		Set<Town> result = new LinkedHashSet<>();
		for (Town town : new ArrayList<>(nation.getTowns()))
			if (getOverridingNation(town) == null)
				result.add(town);

		TownyUniverse universe = TownyUniverse.getInstance();
		for (UUID townUUID : InfluenceStore.getExtraSphereTownUUIDs(nation)) {
			Town town = universe.getTown(townUUID);
			if (town != null && nation.equals(getOverridingNation(town)))
				result.add(town);
		}
		return result;
	}

	public static int getSphereResidentCount(Nation nation) {
		return getSphereTowns(nation).stream().mapToInt(Town::getNumResidents).sum();
	}

	public static int getSphereOnlineResidentCount(Nation nation) {
		TownyAPI api = TownyAPI.getInstance();
		return getSphereTowns(nation).stream().mapToInt(town -> api.getOnlinePlayers(town).size()).sum();
	}

	/**
	 * Get the nation influences on a town, highest first, skipping nations which no longer exist.
	 */
	public static List<Map.Entry<Nation, Integer>> getNationInfluences(Town town) {
		List<Map.Entry<Nation, Integer>> result = new ArrayList<>();
		TownyUniverse universe = TownyUniverse.getInstance();
		for (NationInfluence influence : InfluenceStore.getNationInfluences(town)) {
			Nation nation = universe.getNation(influence.nationUUID());
			if (nation != null)
				result.add(Map.entry(nation, influence.amount()));
		}
		return result;
	}
}
