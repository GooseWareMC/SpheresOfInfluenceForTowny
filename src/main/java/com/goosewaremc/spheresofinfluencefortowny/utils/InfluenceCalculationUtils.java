package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.WorldCoord;

/**
 * Calculates nation influences on towns, reading Towny's towns and nations directly.
 *
 * Must run on the main thread (the global region thread on Folia).
 */
public class InfluenceCalculationUtils {

	/**
	 * @param townInfluences         town uuid -> (nation uuid -> influence on that town), highest first.
	 * @param overridingNations      town uuid -> uuid of the nation overriding that town (only for overridden towns).
	 * @param nationSphereForeignTowns nation uuid -> uuids of towns outside the nation which are in its sphere of influence.
	 */
	public record ResultOfInfluenceCalculation(Map<UUID, Map<UUID, Integer>> townInfluences,
	                                           Map<UUID, UUID> overridingNations,
	                                           Map<UUID, Set<UUID>> nationSphereForeignTowns) {}

	/**
	 * Calculate the influence of every nation on every town.
	 */
	public static ResultOfInfluenceCalculation calculate() {
		List<Town> towns = new ArrayList<>(TownyUniverse.getInstance().getTowns());

		Map<UUID, Map<UUID, Integer>> townInfluences = new HashMap<>();
		Map<UUID, UUID> overridingNations = new HashMap<>();
		Map<UUID, Set<UUID>> nationSphereForeignTowns = new HashMap<>();

		// Find the towns which give out influence (those with a home block and a nation),
		// and work out the part of their power which does not depend on the target town.
		Map<Town, Double> basePowers = new HashMap<>();
		Map<Nation, Double> nationPowers = new HashMap<>();
		SpatialIndex sources = new SpatialIndex(Math.max(1.0, ConfigUtil.getMaxRange()));
		for (Town town : towns) {
			Nation nation = town.getNationOrNull();
			if (getHomeCoord(town) == null || nation == null)
				continue;
			double nationPower = nationPowers.computeIfAbsent(nation, InfluenceCalculationUtils::calculateNationPower);
			basePowers.put(town, calculateBasePower(town, nationPower));
			sources.add(town);
		}

		for (Town target : towns) {
			if (getHomeCoord(target) == null)
				continue;

			Map<UUID, Double> powerByNation = new HashMap<>();
			for (Town source : sources.getCandidates(target)) {
				double power = calculatePower(source, basePowers.get(source), target);
				if (power > 0)
					powerByNation.merge(source.getNationOrNull().getUUID(), power, Double::sum);
			}
			// Influences are whole numbers. Any which round to 0 are dropped entirely,
			// so they are never stored, shown, or used to override a town.
			List<Map.Entry<UUID, Integer>> influences = new ArrayList<>(powerByNation.size());
			powerByNation.forEach((nationUUID, amount) -> {
				int rounded = (int) Math.round(amount);
				if (rounded > 0)
					influences.add(Map.entry(nationUUID, rounded));
			});
			if (influences.isEmpty())
				continue;

			Nation targetNation = target.getNationOrNull();
			UUID targetNationUUID = targetNation == null ? null : targetNation.getUUID();
			influences.sort(influenceOrder(targetNationUUID));
			Map<UUID, Integer> sortedInfluences = new LinkedHashMap<>();
			for (Map.Entry<UUID, Integer> influence : influences)
				sortedInfluences.put(influence.getKey(), influence.getValue());
			townInfluences.put(target.getUUID(), sortedInfluences);

			UUID topNation = influences.get(0).getKey();
			if (!topNation.equals(targetNationUUID)) {
				overridingNations.put(target.getUUID(), topNation);
				nationSphereForeignTowns.computeIfAbsent(topNation, k -> new HashSet<>()).add(target.getUUID());
			}
		}

		return new ResultOfInfluenceCalculation(townInfluences, overridingNations, nationSphereForeignTowns);
	}

	/**
	 * Highest first. On a tie, the target town's own nation wins, so a town is never
	 * overridden by a nation which only equals its own nation's influence.
	 * Remaining ties are broken by uuid, for a stable result between cycles.
	 */
	private static Comparator<Map.Entry<UUID, Integer>> influenceOrder(@Nullable UUID targetNationUUID) {
		return Comparator.comparingInt((Map.Entry<UUID, Integer> i) -> i.getValue()).reversed()
				.thenComparing(i -> !i.getKey().equals(targetNationUUID))
				.thenComparing(i -> i.getKey().toString());
	}

	/**
	 * The nation's contribution to the power of each of its towns.
	 */
	private static double calculateNationPower(Nation nation) {
		return nation.getNumResidents() * ConfigUtil.getPerSourceNationResident()
				+ nation.getNumTownblocks() * ConfigUtil.getPerSourceNationClaim();
	}

	/**
	 * The power of a source town before the target-dependent multipliers.
	 */
	private static double calculateBasePower(Town source, double nationPower) {
		// Additions (use all)
		double power = source.getNumResidents() * ConfigUtil.getPerSourceTownResident()
				+ source.getNumTownBlocks() * ConfigUtil.getPerSourceTownClaim()
				+ nationPower;

		// Fixed multipliers (use any that apply)
		if (source.isCapital())
			power *= ConfigUtil.getCapitalMultiplier();
		if (source.isNeutral())
			power *= ConfigUtil.getNeutralMultiplier();

		return power;
	}

	/**
	 * Calculate the power of influence on a target town from a given source town.
	 */
	private static double calculatePower(Town source, double basePower, Town target) {
		WorldCoord sourceCoord = getHomeCoord(source);
		WorldCoord targetCoord = getHomeCoord(target);
		if (!sourceCoord.getWorldName().equals(targetCoord.getWorldName()))
			return 0;

		double distance = Math.hypot(sourceCoord.getX() - targetCoord.getX(), sourceCoord.getZ() - targetCoord.getZ()) * TownySettings.getTownBlockSize();
		if (distance > ConfigUtil.getMaxRange())
			return 0;

		// Dynamic multipliers (use just 1)
		double power = basePower * getDynamicMultiplier(source, target);

		// Distance drop-off (simple power law, in increments)
		power *= getDistanceMultiplier(distance);

		return power;
	}

	private static double getDynamicMultiplier(Town source, Town target) {
		if (source.equals(target))
			return ConfigUtil.getSourceTownIsTargetTownMultiplier();

		Nation targetNation = target.getNationOrNull();
		if (targetNation == null)
			return 1;

		Nation sourceNation = source.getNationOrNull();
		if (sourceNation.equals(targetNation))
			return ConfigUtil.getSameNationMultiplier();

		if (targetNation.hasAlly(sourceNation))
			return ConfigUtil.getAlliedMultiplier();

		if (targetNation.hasEnemy(sourceNation))
			return ConfigUtil.getEnemiedMultiplier();

		return 1;
	}

	private static double getDistanceMultiplier(double distance) {
		if (ConfigUtil.getDropOffIncrementRange() <= 0)
			return 1;
		int increments = (int) Math.floor(distance / ConfigUtil.getDropOffIncrementRange());
		return 1.0 / Math.pow(1 + increments, ConfigUtil.getDropOffExponent());
	}

	@Nullable
	private static WorldCoord getHomeCoord(Town town) {
		var homeBlock = town.getHomeBlockOrNull();
		return homeBlock == null ? null : homeBlock.getWorldCoord();
	}

	/**
	 * Buckets source towns into square cells the size of the max range,
	 * so each target only needs to check its own and the 8 neighbouring cells.
	 */
	private static class SpatialIndex {
		private final double cellSize;
		private final Map<String, Map<Long, List<Town>>> cellsByWorld = new HashMap<>();

		SpatialIndex(double cellSize) {
			this.cellSize = cellSize;
		}

		void add(Town town) {
			WorldCoord coord = getHomeCoord(town);
			cellsByWorld.computeIfAbsent(coord.getWorldName(), k -> new HashMap<>())
					.computeIfAbsent(key(cell(coord.getX()), cell(coord.getZ())), k -> new ArrayList<>())
					.add(town);
		}

		List<Town> getCandidates(Town target) {
			WorldCoord coord = getHomeCoord(target);
			Map<Long, List<Town>> cells = cellsByWorld.get(coord.getWorldName());
			if (cells == null)
				return List.of();
			List<Town> candidates = new ArrayList<>();
			int cx = cell(coord.getX());
			int cz = cell(coord.getZ());
			for (int dx = -1; dx <= 1; dx++)
				for (int dz = -1; dz <= 1; dz++) {
					List<Town> cell = cells.get(key(cx + dx, cz + dz));
					if (cell != null)
						candidates.addAll(cell);
				}
			return candidates;
		}

		/** The cell containing a town block coordinate. */
		private int cell(int townBlockCoord) {
			return (int) Math.floor(townBlockCoord * TownySettings.getTownBlockSize() / cellSize);
		}

		private static long key(int x, int z) {
			return ((long) x << 32) | (z & 0xffffffffL);
		}
	}
}
