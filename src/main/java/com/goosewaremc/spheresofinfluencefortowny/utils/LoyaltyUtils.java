package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

/**
 * The rules for town loyalty points.
 *
 * Each town holds loyalty points for each nation. Every hour the points decay, the nations' influence
 * on the town is added, and the total is capped. Players see each nation's share of the points as a percentage.
 */
public final class LoyaltyUtils {

	/** Loyalty points gained for each 1 influence. Keeps rounding losses small, even for weak influences. */
	static final int POINTS_PER_INFLUENCE = 100;

	private LoyaltyUtils() {}

	/**
	 * Apply one hour's change to a town's loyalty points.
	 *
	 * @param loyalties    nation uuid -> current loyalty points.
	 * @param influences   nation uuid -> influence on the town this hour, unrounded.
	 * @param decayPercent percentage of points each nation loses, rounded down, before the influence is added.
	 * @param cap          the most points the town can hold in total.
	 * @return nation uuid -> new loyalty points, highest first. Nations left with no points are removed.
	 */
	public static Map<UUID, Long> applyHourlyChange(Map<UUID, Long> loyalties, Map<UUID, Double> influences, double decayPercent, long cap) {
		Map<UUID, Long> points = new HashMap<>();

		// Decay. The small addition stops a whole result, like 5544.0, being rounded down to 5543 by floating point error.
		double keptFraction = (100 - decayPercent) / 100;
		loyalties.forEach((nationUUID, amount) -> points.put(nationUUID, (long) Math.floor(amount * keptFraction + 1e-9)));

		// Influence
		influences.forEach((nationUUID, influence) -> points.merge(nationUUID, (long) Math.floor(influence * POINTS_PER_INFLUENCE), Long::sum));

		// Cap
		long total = points.values().stream().mapToLong(Long::longValue).sum();
		if (total > cap)
			points.replaceAll((nationUUID, amount) -> (long) Math.floor((double) amount * cap / total));

		points.values().removeIf(amount -> amount <= 0);
		return sortHighestFirst(points);
	}

	/**
	 * Get the nation with the most loyalty points.
	 * On a tie, the town's own nation wins. Remaining ties are broken by uuid, for a stable result.
	 *
	 * @return the nation's uuid, or null if there are no loyalty points.
	 */
	@Nullable
	public static UUID getTopNation(Map<UUID, Long> loyalties, @Nullable UUID ownNationUUID) {
		return loyalties.entrySet().stream()
				.max(Comparator.comparingLong((Map.Entry<UUID, Long> e) -> e.getValue())
						.thenComparing(e -> e.getKey().equals(ownNationUUID))
						.thenComparing(e -> e.getKey().toString(), Comparator.reverseOrder()))
				.map(Map.Entry::getKey)
				.orElse(null);
	}

	/**
	 * @return the key's exact share of all the loyalty points, from 0 to 100. 0 if there are no points.
	 */
	public static <K> double getSharePercent(Map<K, Long> loyalties, K key) {
		long total = loyalties.values().stream().mapToLong(Long::longValue).sum();
		if (total <= 0)
			return 0;
		return 100.0 * loyalties.getOrDefault(key, 0L) / total;
	}

	/**
	 * Turn loyalty points into whole percentages for display, e.g. "62%".
	 * The percentages add up to 100. A share which rounds to 0 is shown as "<1%",
	 * and a share which rounds to 100 while other nations are listed is shown as ">99%".
	 *
	 * @param loyalties anything (e.g. a nation) -> loyalty points.
	 * @return the same keys -> percentage text, highest first.
	 */
	public static <K> Map<K, String> toDisplayPercentages(Map<K, Long> loyalties) {
		List<Map.Entry<K, Long>> entries = new ArrayList<>(loyalties.entrySet());
		entries.removeIf(e -> e.getValue() <= 0);
		entries.sort(Map.Entry.<K, Long>comparingByValue().reversed());
		long total = entries.stream().mapToLong(Map.Entry::getValue).sum();

		// Round every share down, then give the missing points to the shares with the largest remainders.
		Map<K, Integer> percentages = new HashMap<>();
		Map<K, Double> remainders = new HashMap<>();
		int sum = 0;
		for (Map.Entry<K, Long> entry : entries) {
			double exact = 100.0 * entry.getValue() / total;
			int roundedDown = (int) Math.floor(exact);
			percentages.put(entry.getKey(), roundedDown);
			remainders.put(entry.getKey(), exact - roundedDown);
			sum += roundedDown;
		}
		List<Map.Entry<K, Long>> byRemainder = new ArrayList<>(entries);
		byRemainder.sort(Comparator.comparingDouble((Map.Entry<K, Long> e) -> remainders.get(e.getKey())).reversed());
		for (int i = 0; i < 100 - sum && i < byRemainder.size(); i++)
			percentages.merge(byRemainder.get(i).getKey(), 1, Integer::sum);

		Map<K, String> result = new LinkedHashMap<>();
		for (Map.Entry<K, Long> entry : entries) {
			int percentage = percentages.get(entry.getKey());
			if (percentage == 0)
				result.put(entry.getKey(), "<1%");
			else if (percentage == 100 && entries.size() > 1)
				result.put(entry.getKey(), ">99%");
			else
				result.put(entry.getKey(), percentage + "%");
		}
		return result;
	}

	/**
	 * @return a percentage for display, e.g. 50 -> "50%", 62.5 -> "62.5%".
	 */
	public static String formatPercent(double percent) {
		return (percent == Math.floor(percent) ? String.valueOf((long) percent) : String.valueOf(percent)) + "%";
	}

	/**
	 * @return the points, highest first. Ties are ordered by uuid, so the stored text only changes when the points do.
	 */
	private static Map<UUID, Long> sortHighestFirst(Map<UUID, Long> points) {
		Map<UUID, Long> result = new LinkedHashMap<>();
		points.entrySet().stream()
				.sorted(Map.Entry.<UUID, Long>comparingByValue().reversed().thenComparing(e -> e.getKey().toString()))
				.forEach(e -> result.put(e.getKey(), e.getValue()));
		return result;
	}
}
