package com.gmail.goosius.spheresofinfluencefortowny.influence;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

/**
 * Pure calculation of nation influences.
 *
 * Works only on immutable snapshots of Towny data, so it is safe to run off the main thread.
 */
public class InfluenceCalculator {

	/** Immutable snapshot of the town data needed for the calculation. */
	public record TownSnapshot(UUID uuid, @Nullable String world, double x, double z, @Nullable UUID nationUUID,
							   int residents, int claims, boolean capital, boolean neutral) {
		boolean hasHomeBlock() {
			return world != null;
		}
	}

	/** Immutable snapshot of the nation data needed for the calculation. */
	public record NationSnapshot(UUID uuid, int residents, int claims, Set<UUID> allies, Set<UUID> enemies) {}

	/** The calculation settings, captured from config at the start of a cycle. */
	public record Params(double maxRange, double dropOffIncrementRange, double dropOffExponent,
						 double perSourceTownResident, double perSourceTownClaim,
						 double perSourceNationResident, double perSourceNationClaim,
						 double capitalMultiplier, double neutralMultiplier,
						 double sourceTownIsTargetTownMultiplier, double sameNationMultiplier,
						 double alliedMultiplier, double enemiedMultiplier) {}

	/**
	 * @param townInfluences         town uuid -> influences on that town, sorted highest first.
	 * @param overridingNations      town uuid -> uuid of the nation overriding that town (only for overridden towns).
	 * @param nationExtraSphereTowns nation uuid -> uuids of towns outside the nation which are in its sphere of influence.
	 */
	public record Result(Map<UUID, List<NationInfluence>> townInfluences,
						 Map<UUID, UUID> overridingNations,
						 Map<UUID, Set<UUID>> nationExtraSphereTowns) {}

	private final Params params;
	private final Map<UUID, NationSnapshot> nations;
	private final Collection<TownSnapshot> towns;

	public InfluenceCalculator(Params params, Collection<TownSnapshot> towns, Map<UUID, NationSnapshot> nations) {
		this.params = params;
		this.towns = towns;
		this.nations = nations;
	}

	public Result calculate() {
		Map<UUID, List<NationInfluence>> townInfluences = new HashMap<>();
		Map<UUID, UUID> overridingNations = new HashMap<>();
		Map<UUID, Set<UUID>> nationExtraSphereTowns = new HashMap<>();

		SpatialIndex sources = new SpatialIndex(Math.max(1.0, params.maxRange()));
		for (TownSnapshot town : towns)
			if (town.hasHomeBlock() && town.nationUUID() != null && nations.containsKey(town.nationUUID()))
				sources.add(town);

		for (TownSnapshot target : towns) {
			if (!target.hasHomeBlock())
				continue;

			Map<UUID, Double> powerByNation = new HashMap<>();
			for (TownSnapshot source : sources.getCandidates(target)) {
				double power = calculatePower(source, target);
				if (power > 0)
					powerByNation.merge(source.nationUUID(), power, Double::sum);
			}
			// Influences are whole numbers. Any which round to 0 are dropped entirely,
			// so they are never stored, shown, or used to override a town.
			List<NationInfluence> influences = new ArrayList<>(powerByNation.size());
			powerByNation.forEach((nationUUID, amount) -> {
				int rounded = (int) Math.round(amount);
				if (rounded > 0)
					influences.add(new NationInfluence(nationUUID, rounded));
			});
			if (influences.isEmpty())
				continue;

			influences.sort(influenceOrder(target.nationUUID()));
			townInfluences.put(target.uuid(), List.copyOf(influences));

			UUID topNation = influences.get(0).nationUUID();
			if (!topNation.equals(target.nationUUID())) {
				overridingNations.put(target.uuid(), topNation);
				nationExtraSphereTowns.computeIfAbsent(topNation, k -> new HashSet<>()).add(target.uuid());
			}
		}

		return new Result(townInfluences, overridingNations, nationExtraSphereTowns);
	}

	/**
	 * Highest first. On a tie, the target town's own nation wins, so a town is never
	 * overridden by a nation which only equals its own nation's influence.
	 * Remaining ties are broken by uuid, for a stable result between cycles.
	 */
	private static Comparator<NationInfluence> influenceOrder(@Nullable UUID targetNationUUID) {
		return Comparator.comparingInt(NationInfluence::amount).reversed()
				.thenComparing(i -> !i.nationUUID().equals(targetNationUUID))
				.thenComparing(i -> i.nationUUID().toString());
	}

	/**
	 * Calculate the power of influence on a target town from a given source town.
	 */
	private double calculatePower(TownSnapshot source, TownSnapshot target) {
		if (!Objects.equals(source.world(), target.world()))
			return 0;

		double distance = Math.hypot(source.x() - target.x(), source.z() - target.z());
		if (distance > params.maxRange())
			return 0;

		NationSnapshot sourceNation = nations.get(source.nationUUID());
		if (sourceNation == null)
			return 0;

		// Additions (use all)
		double power = source.residents() * params.perSourceTownResident()
				+ source.claims() * params.perSourceTownClaim()
				+ sourceNation.residents() * params.perSourceNationResident()
				+ sourceNation.claims() * params.perSourceNationClaim();

		// Fixed multipliers (use any that apply)
		if (source.capital())
			power *= params.capitalMultiplier();
		if (source.neutral())
			power *= params.neutralMultiplier();

		// Dynamic multipliers (use just 1)
		power *= getDynamicMultiplier(source, sourceNation, target);

		// Distance drop-off (simple power law, in increments)
		power *= getDistanceMultiplier(distance);

		return power;
	}

	private double getDynamicMultiplier(TownSnapshot source, NationSnapshot sourceNation, TownSnapshot target) {
		if (source.uuid().equals(target.uuid()))
			return params.sourceTownIsTargetTownMultiplier();

		UUID targetNationUUID = target.nationUUID();
		if (targetNationUUID == null)
			return 1;

		if (sourceNation.uuid().equals(targetNationUUID))
			return params.sameNationMultiplier();

		NationSnapshot targetNation = nations.get(targetNationUUID);
		if (targetNation == null)
			return 1;

		if (targetNation.allies().contains(sourceNation.uuid()))
			return params.alliedMultiplier();

		if (targetNation.enemies().contains(sourceNation.uuid()))
			return params.enemiedMultiplier();

		return 1;
	}

	private double getDistanceMultiplier(double distance) {
		if (params.dropOffIncrementRange() <= 0)
			return 1;
		int increments = (int) Math.floor(distance / params.dropOffIncrementRange());
		return 1.0 / Math.pow(1 + increments, params.dropOffExponent());
	}

	/**
	 * Buckets source towns into square cells the size of the max range,
	 * so each target only needs to check its own and the 8 neighbouring cells.
	 */
	private static class SpatialIndex {
		private final double cellSize;
		private final Map<String, Map<Long, List<TownSnapshot>>> cellsByWorld = new HashMap<>();

		SpatialIndex(double cellSize) {
			this.cellSize = cellSize;
		}

		void add(TownSnapshot town) {
			cellsByWorld.computeIfAbsent(town.world(), k -> new HashMap<>())
					.computeIfAbsent(key(cell(town.x()), cell(town.z())), k -> new ArrayList<>())
					.add(town);
		}

		List<TownSnapshot> getCandidates(TownSnapshot target) {
			Map<Long, List<TownSnapshot>> cells = cellsByWorld.get(target.world());
			if (cells == null)
				return List.of();
			List<TownSnapshot> candidates = new ArrayList<>();
			int cx = cell(target.x());
			int cz = cell(target.z());
			for (int dx = -1; dx <= 1; dx++)
				for (int dz = -1; dz <= 1; dz++) {
					List<TownSnapshot> cell = cells.get(key(cx + dx, cz + dz));
					if (cell != null)
						candidates.addAll(cell);
				}
			return candidates;
		}

		private int cell(double coord) {
			return (int) Math.floor(coord / cellSize);
		}

		private static long key(int x, int z) {
			return ((long) x << 32) | (z & 0xffffffffL);
		}
	}
}
