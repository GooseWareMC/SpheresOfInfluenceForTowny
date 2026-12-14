package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.jetbrains.annotations.Nullable;

import com.goosewaremc.spheresofinfluencefortowny.events.InfluenceCalculationEvent;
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
	 * Calculate the influence of every nation on every town.
	 *
	 * @return town uuid -> (nation uuid -> influence on that town). Influences are not rounded.
	 *         Towns with no influence on them are left out.
	 */
	public static Map<UUID, Map<UUID, Double>> calculate() {
		List<Town> towns = new ArrayList<>(TownyUniverse.getInstance().getTowns());
		Map<UUID, Map<UUID, Double>> townInfluences = new HashMap<>();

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
			basePowers.put(town, calculateBaseInfluence(town, nationPower).total());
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
			if (!powerByNation.isEmpty())
				townInfluences.put(target.getUUID(), powerByNation);
		}
		return townInfluences;
	}

	/**
	 * The nation's contribution to the power of each of its towns.
	 */
	private static double calculateNationPower(Nation nation) {
		return nation.getNumResidents() * ConfigUtil.getPerSourceNationResident()
				+ nation.getNumTownblocks() * ConfigUtil.getPerSourceNationClaim();
	}

	/**
	 * A source town's influence before the target-dependent multipliers, split into what it comes from.
	 *
	 * @param additions influence added by other plugins, by name
	 */
	public record BaseInfluence(double residents, double claims, double nation, Map<String, Double> additions,
			double capitalMultiplier, double neutralMultiplier, double occupiedMultiplier) {

		public double total() {
			double sum = residents + claims + nation;
			for (double addition : additions.values())
				sum += addition;
			return sum * capitalMultiplier * neutralMultiplier * occupiedMultiplier;
		}
	}

	/**
	 * @return the town's base influence, or null if it gives out none, because it has no home block or nation.
	 */
	@Nullable
	public static BaseInfluence getBaseInfluence(Town town) {
		Nation nation = town.getNationOrNull();
		if (getHomeCoord(town) == null || nation == null)
			return null;
		return calculateBaseInfluence(town, calculateNationPower(nation));
	}

	private static BaseInfluence calculateBaseInfluence(Town source, double nationPower) {
		InfluenceCalculationEvent event = new InfluenceCalculationEvent(source);
		Bukkit.getPluginManager().callEvent(event);

		return new BaseInfluence(
				// Additions (use all)
				source.getNumResidents() * ConfigUtil.getPerSourceTownResident(),
				source.getNumTownBlocks() * ConfigUtil.getPerSourceTownClaim(),
				nationPower,
				event.getAdditions(),
				// Fixed multipliers (use any that apply)
				source.isCapital() ? ConfigUtil.getCapitalMultiplier() : 1,
				source.isNeutral() ? ConfigUtil.getNeutralMultiplier() : 1,
				source.isConquered() ? ConfigUtil.getOccupiedMultiplier() : 1);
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
