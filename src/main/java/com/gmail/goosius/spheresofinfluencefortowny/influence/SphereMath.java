package com.gmail.goosius.spheresofinfluencefortowny.influence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Small pure helpers used when applying spheres of influence to displayed values.
 */
public final class SphereMath {

	private SphereMath() {}

	/**
	 * Adjust a nation level modifier by the difference between a nation's sphere-of-influence value
	 * and its raw value. The given modifier may be hypothetical, so it is shifted rather than replaced.
	 * Never returns less than 0.
	 */
	public static int adjustNationLevelModifier(int modifier, int rawValue, int sphereValue) {
		return Math.max(0, modifier + sphereValue - rawValue);
	}

	/**
	 * Sort highest value first. Each element's value is computed once.
	 * The sort is stable, so elements with equal values keep their original order.
	 */
	public static <T> List<T> sortByValueDescending(List<T> items, ToIntFunction<T> value) {
		Map<T, Integer> values = new HashMap<>();
		for (T item : items)
			values.put(item, value.applyAsInt(item));
		List<T> sorted = new ArrayList<>(items);
		sorted.sort(Comparator.comparingInt((T item) -> values.get(item)).reversed());
		return sorted;
	}
}
