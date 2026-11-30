package com.gmail.goosius.spheresofinfluencefortowny.influence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class SphereMathTest {

	@Test
	void nationLevelModifierIsShiftedBySphereDifference() {
		// Raw 10 residents, sphere 25 residents, modifier as given by Towny
		assertEquals(25, SphereMath.adjustNationLevelModifier(10, 10, 25));
		// Hypothetical modifier: "what if we had 40 residents?"
		assertEquals(55, SphereMath.adjustNationLevelModifier(40, 10, 25));
		// Losing towns to other spheres lowers the level
		assertEquals(4, SphereMath.adjustNationLevelModifier(10, 10, 4));
	}

	@Test
	void nationLevelModifierNeverGoesBelowZero() {
		assertEquals(0, SphereMath.adjustNationLevelModifier(2, 10, 1));
	}

	@Test
	void sortsHighestFirstAndKeepsOrderOfTies() {
		Map<String, Integer> values = Map.of("a", 1, "b", 5, "c", 3, "d", 5, "e", 1);
		List<String> sorted = SphereMath.sortByValueDescending(List.of("a", "b", "c", "d", "e"), values::get);
		assertEquals(List.of("b", "d", "c", "a", "e"), sorted);
	}

	@Test
	void sortComputesEachValueOnceAndDoesNotModifyInput() {
		List<String> input = new ArrayList<>(List.of("x", "yy", "zzz"));
		AtomicInteger calls = new AtomicInteger();
		List<String> sorted = SphereMath.sortByValueDescending(input, s -> {
			calls.incrementAndGet();
			return s.length();
		});
		assertEquals(List.of("zzz", "yy", "x"), sorted);
		assertEquals(List.of("x", "yy", "zzz"), input);
		assertEquals(3, calls.get());
	}
}
