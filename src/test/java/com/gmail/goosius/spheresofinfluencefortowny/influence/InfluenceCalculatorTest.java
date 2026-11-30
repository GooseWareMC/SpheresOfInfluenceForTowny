package com.gmail.goosius.spheresofinfluencefortowny.influence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.gmail.goosius.spheresofinfluencefortowny.config.InfluenceConfig;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.NationSnapshot;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.Params;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.Result;
import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.TownSnapshot;

class InfluenceCalculatorTest {

	private static final String WORLD = "world";

	/*
	 * Test fixtures
	 */

	/** Builder for Params, starting from "1 per town resident, everything else neutral, no drop-off". */
	private static final class P {
		double maxRange = 1000, increment = 0, exponent = 1;
		double townResident = 1, townClaim = 0, nationResident = 0, nationClaim = 0;
		double capital = 1, neutral = 1, self = 1, sameNation = 1, allied = 1, enemied = 1;

		Params build() {
			return new Params(maxRange, increment, exponent, townResident, townClaim, nationResident, nationClaim,
					capital, neutral, self, sameNation, allied, enemied);
		}
	}

	private static final class World {
		final List<TownSnapshot> towns = new ArrayList<>();
		final Map<UUID, NationSnapshot> nations = new HashMap<>();
		private final Map<UUID, Set<UUID>> allies = new HashMap<>();
		private final Map<UUID, Set<UUID>> enemies = new HashMap<>();
		private final List<UUID> nationOrder = new ArrayList<>();

		UUID nation() {
			UUID uuid = UUID.randomUUID();
			nationOrder.add(uuid);
			allies.put(uuid, new java.util.HashSet<>());
			enemies.put(uuid, new java.util.HashSet<>());
			return uuid;
		}

		/** Mark {@code ally} as an ally of {@code of} (one way, as Towny stores it). */
		void ally(UUID of, UUID ally) {
			allies.get(of).add(ally);
		}

		void enemy(UUID of, UUID enemy) {
			enemies.get(of).add(enemy);
		}

		UUID town(UUID nation, double x, double z, int residents) {
			return town(nation, WORLD, x, z, residents, 0, false, false);
		}

		UUID town(UUID nation, String world, double x, double z, int residents, int claims, boolean capital, boolean neutral) {
			UUID uuid = UUID.randomUUID();
			towns.add(new TownSnapshot(uuid, world, x, z, nation, residents, claims, capital, neutral));
			return uuid;
		}

		/** Builds nation snapshots with resident/claim totals summed from towns, as the controller does. */
		Result calculate(Params params) {
			for (UUID uuid : nationOrder) {
				int residents = 0, claims = 0;
				for (TownSnapshot t : towns)
					if (uuid.equals(t.nationUUID())) {
						residents += t.residents();
						claims += t.claims();
					}
				nations.put(uuid, new NationSnapshot(uuid, residents, claims, Set.copyOf(allies.get(uuid)), Set.copyOf(enemies.get(uuid))));
			}
			return new InfluenceCalculator(params, towns, nations).calculate();
		}
	}

	private static Map<UUID, Integer> influenceMap(Result result, UUID town) {
		Map<UUID, Integer> map = new HashMap<>();
		for (NationInfluence i : result.townInfluences().getOrDefault(town, List.of()))
			map.put(i.nationUUID(), i.amount());
		return map;
	}

	private static int influence(Result result, UUID town, UUID nation) {
		return influenceMap(result, town).getOrDefault(nation, 0);
	}

	/*
	 * Power formula
	 */

	@Nested
	class PowerFormula {

		@Test
		void townInfluencesItselfByItsResidents() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, 0, 0, 7);
			Result r = w.calculate(new P().build());
			assertEquals(List.of(new NationInfluence(n, 7)), r.townInfluences().get(t));
			assertTrue(r.overridingNations().isEmpty());
		}

		@Test
		void allAdditionsAreSummed() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, WORLD, 0, 0, 10, 100, false, false);
			w.town(n, WORLD, 5000, 5000, 30, 300, false, false); // out of range, but counts towards nation totals
			P p = new P();
			p.townResident = 2;       // 10 * 2      = 20
			p.townClaim = 0.1;        // 100 * 0.1   = 10
			p.nationResident = 0.5;   // 40 * 0.5    = 20
			p.nationClaim = 0.01;     // 400 * 0.01  = 4
			Result r = w.calculate(p.build());
			assertEquals(54, influence(r, t, n));
		}

		@Test
		void defaultConfigGivesExpectedSelfInfluence() {
			// Capital town, alone in its nation: 10 residents, 20 claims.
			// Base = 10*1 + 20*0.05 + 10*0.01 + 20*0.0005 = 11.11
			// x1.5 capital, x2 source is target = 33.33 -> 33
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, WORLD, 0, 0, 10, 20, true, false);
			Result r = w.calculate(InfluenceConfig.DEFAULTS.toParams());
			assertEquals(33, influence(r, t, n));
		}

		@Test
		void capitalMultiplierApplies() {
			World w = new World();
			UUID n = w.nation();
			UUID capital = w.town(n, WORLD, 0, 0, 10, 0, true, false);
			UUID normal = w.town(n, WORLD, 9000, 0, 10, 0, false, false);
			P p = new P();
			p.capital = 3;
			Result r = w.calculate(p.build());
			assertEquals(30, influence(r, capital, n));
			assertEquals(10, influence(r, normal, n));
		}

		@Test
		void neutralMultiplierApplies() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, WORLD, 0, 0, 10, 0, false, true);
			P p = new P();
			p.neutral = 0.5;
			assertEquals(5, influence(w.calculate(p.build()), t, n));
		}

		@Test
		void fixedMultipliersStack() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, WORLD, 0, 0, 10, 0, true, true);
			P p = new P();
			p.capital = 4;
			p.neutral = 0.5;
			assertEquals(20, influence(w.calculate(p.build()), t, n));
		}
	}

	/*
	 * Dynamic multipliers: only the first that applies
	 */

	@Nested
	class DynamicMultipliers {

		private P distinctMultipliers() {
			P p = new P();
			p.self = 2;
			p.sameNation = 3;
			p.allied = 5;
			p.enemied = 7;
			return p;
		}

		@Test
		void selfMultiplierTakesPrecedenceOverSameNation() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, 0, 0, 10);
			assertEquals(20, influence(w.calculate(distinctMultipliers().build()), t, n));
		}

		@Test
		void sameNationMultiplier() {
			World w = new World();
			UUID n = w.nation();
			w.town(n, 0, 0, 10);
			UUID target = w.town(n, 10, 0, 0);
			assertEquals(30, influence(w.calculate(distinctMultipliers().build()), target, n));
		}

		@Test
		void alliedMultiplierUsesTargetNationsAllies() {
			World w = new World();
			UUID source = w.nation();
			UUID targetNation = w.nation();
			w.ally(targetNation, source);
			w.town(source, 0, 0, 10);
			UUID target = w.town(targetNation, 10, 0, 0);
			assertEquals(50, influence(w.calculate(distinctMultipliers().build()), target, source));
		}

		@Test
		void allianceIsCheckedFromTheTargetsSide() {
			World w = new World();
			UUID source = w.nation();
			UUID targetNation = w.nation();
			w.ally(source, targetNation); // source considers target an ally, but not vice versa
			w.town(source, 0, 0, 10);
			UUID target = w.town(targetNation, 10, 0, 0);
			assertEquals(10, influence(w.calculate(distinctMultipliers().build()), target, source));
		}

		@Test
		void enemiedMultiplier() {
			World w = new World();
			UUID source = w.nation();
			UUID targetNation = w.nation();
			w.enemy(targetNation, source);
			w.town(source, 0, 0, 10);
			UUID target = w.town(targetNation, 10, 0, 0);
			assertEquals(70, influence(w.calculate(distinctMultipliers().build()), target, source));
		}

		@Test
		void allyTakesPrecedenceOverEnemy() {
			World w = new World();
			UUID source = w.nation();
			UUID targetNation = w.nation();
			w.ally(targetNation, source);
			w.enemy(targetNation, source);
			w.town(source, 0, 0, 10);
			UUID target = w.town(targetNation, 10, 0, 0);
			assertEquals(50, influence(w.calculate(distinctMultipliers().build()), target, source));
		}

		@Test
		void unrelatedForeignNationGetsNoMultiplier() {
			World w = new World();
			UUID source = w.nation();
			UUID targetNation = w.nation();
			w.town(source, 0, 0, 10);
			UUID target = w.town(targetNation, 10, 0, 0);
			assertEquals(10, influence(w.calculate(distinctMultipliers().build()), target, source));
		}

		@Test
		void nationlessTargetGetsNoMultiplier() {
			World w = new World();
			UUID source = w.nation();
			w.town(source, 0, 0, 10);
			UUID target = w.town(null, 10, 0, 0);
			assertEquals(10, influence(w.calculate(distinctMultipliers().build()), target, source));
		}
	}

	/*
	 * Distance
	 */

	@Nested
	class Distance {

		private int influenceAtDistance(double distance, P p) {
			World w = new World();
			UUID source = w.nation();
			UUID other = w.nation();
			w.town(source, 0, 0, 120);
			UUID target = w.town(other, distance, 0, 0);
			return influence(w.calculate(p.build()), target, source);
		}

		@Test
		void inverseDropOffInIncrements() {
			P p = new P();
			p.increment = 200;
			p.exponent = 1;
			assertEquals(120, influenceAtDistance(0, p));
			assertEquals(120, influenceAtDistance(199.9, p));
			assertEquals(60, influenceAtDistance(200, p));
			assertEquals(60, influenceAtDistance(399, p));
			assertEquals(40, influenceAtDistance(400, p));
			assertEquals(30, influenceAtDistance(650, p));
		}

		@Test
		void inverseSquareDropOff() {
			P p = new P();
			p.increment = 200;
			p.exponent = 2;
			assertEquals(120, influenceAtDistance(100, p));
			assertEquals(30, influenceAtDistance(250, p));
			assertEquals(13, influenceAtDistance(450, p)); // 120 / 9 = 13.33
		}

		@Test
		void zeroIncrementDisablesDropOff() {
			P p = new P();
			p.increment = 0;
			assertEquals(120, influenceAtDistance(999, p));
		}

		@Test
		void diagonalDistanceIsEuclidean() {
			P p = new P();
			p.increment = 100;
			World w = new World();
			UUID source = w.nation();
			w.town(source, 0, 0, 120);
			UUID near = w.town(w.nation(), 60, 79, 0);  // distance ~99.2 -> x1
			UUID far = w.town(w.nation(), 80, 60, 0);   // distance 100   -> x1/2
			Result r = w.calculate(p.build());
			assertEquals(120, influence(r, near, source));
			assertEquals(60, influence(r, far, source));
		}

		@Test
		void maxRangeIsInclusive() {
			P p = new P();
			p.maxRange = 500;
			assertEquals(120, influenceAtDistance(500, p));
			assertEquals(0, influenceAtDistance(500.01, p));
		}

		@Test
		void zeroMaxRangeOnlyAffectsTownsAtTheSameSpot() {
			P p = new P();
			p.maxRange = 0;
			assertEquals(120, influenceAtDistance(0, p));
			assertEquals(0, influenceAtDistance(1, p));
		}

		@Test
		void differentWorldsDoNotInfluenceEachOther() {
			World w = new World();
			UUID source = w.nation();
			w.town(source, "world", 0, 0, 10, 0, false, false);
			UUID target = w.town(w.nation(), "world_nether", 0, 0, 0, 0, false, false);
			Result r = w.calculate(new P().build());
			assertFalse(r.townInfluences().containsKey(target));
		}

		@Test
		void negativeCoordinatesAcrossCellBoundaries() {
			P p = new P();
			p.maxRange = 100;
			World w = new World();
			UUID source = w.nation();
			w.town(source, -1, -1, 10);
			UUID target = w.town(w.nation(), 50, 50, 0);   // ~72 blocks away, in a neighbouring cell
			UUID tooFar = w.town(w.nation(), -150, -1, 0); // 149 blocks away
			Result r = w.calculate(p.build());
			assertEquals(10, influence(r, target, source));
			assertEquals(0, influence(r, tooFar, source));
		}
	}

	/*
	 * Which towns take part
	 */

	@Nested
	class Participants {

		@Test
		void townsWithoutHomeBlockAreIgnored() {
			World w = new World();
			UUID n = w.nation();
			UUID noHome = w.town(n, null, 0, 0, 50, 0, false, false);
			UUID target = w.town(w.nation(), 0, 0, 0);
			Result r = w.calculate(new P().build());
			assertFalse(r.townInfluences().containsKey(noHome));
			assertEquals(0, influence(r, target, n));
		}

		@Test
		void nationlessTownsGiveNoInfluence() {
			World w = new World();
			w.town(null, 0, 0, 50);
			UUID target = w.town(null, 10, 0, 5);
			Result r = w.calculate(new P().build());
			assertFalse(r.townInfluences().containsKey(target));
		}

		@Test
		void sourceWhoseNationIsUnknownIsIgnored() {
			World w = new World();
			UUID ghostNation = UUID.randomUUID(); // never registered as a nation
			w.town(ghostNation, 0, 0, 50);
			UUID target = w.town(null, 10, 0, 0);
			Result r = w.calculate(new P().build());
			assertFalse(r.townInfluences().containsKey(target));
		}

		@Test
		void influencesFromTownsOfOneNationAreSummed() {
			World w = new World();
			UUID n = w.nation();
			w.town(n, 0, 0, 10);
			w.town(n, 20, 0, 15);
			w.town(n, 40, 0, 25);
			UUID target = w.town(null, 10, 0, 0);
			assertEquals(50, influence(w.calculate(new P().build()), target, n));
		}

		@Test
		void nationlessTargetIsOverriddenByAnyInfluence() {
			World w = new World();
			UUID n = w.nation();
			w.town(n, 0, 0, 10);
			UUID target = w.town(null, 10, 0, 0);
			Result r = w.calculate(new P().build());
			assertEquals(n, r.overridingNations().get(target));
			assertEquals(Set.of(target), r.nationExtraSphereTowns().get(n));
		}
	}

	/*
	 * Rounding, ordering and overriding
	 */

	@Nested
	class Results {

		@Test
		void influencesRoundToWholeNumbers() {
			World w = new World();
			UUID n = w.nation();
			UUID t = w.town(n, 0, 0, 5);
			P p = new P();
			p.townResident = 0.5; // 2.5 -> 3
			assertEquals(3, influence(w.calculate(p.build()), t, n));
		}

		@Test
		void influencesRoundingToZeroAreDropped() {
			World w = new World();
			UUID strong = w.nation();
			UUID weak = w.nation();
			UUID target = w.town(strong, 0, 0, 10);
			w.town(weak, 10, 0, 1);
			P p = new P();
			p.townResident = 0.4; // strong: 4, weak: 0.4 -> 0, dropped
			Result r = w.calculate(p.build());
			assertEquals(List.of(new NationInfluence(strong, 4)), r.townInfluences().get(target));
		}

		@Test
		void townWithOnlyZeroInfluencesHasNoEntryAndIsNotOverridden() {
			World w = new World();
			UUID foreign = w.nation();
			w.town(foreign, 0, 0, 1);
			UUID target = w.town(w.nation(), WORLD, 10, 0, 0, 0, false, false);
			P p = new P();
			p.townResident = 0.3;
			Result r = w.calculate(p.build());
			assertFalse(r.townInfluences().containsKey(target));
			assertNull(r.overridingNations().get(target));
		}

		@Test
		void influencesAreSortedHighestFirst() {
			World w = new World();
			UUID a = w.nation(), b = w.nation(), c = w.nation();
			w.town(a, 0, 0, 5);
			w.town(b, 10, 0, 20);
			w.town(c, 20, 0, 10);
			UUID target = w.town(null, 5, 0, 0);
			List<NationInfluence> influences = w.calculate(new P().build()).townInfluences().get(target);
			assertEquals(List.of(new NationInfluence(b, 20), new NationInfluence(c, 10), new NationInfluence(a, 5)), influences);
		}

		@Test
		void strongerForeignNationOverridesTown() {
			World w = new World();
			UUID home = w.nation();
			UUID foreign = w.nation();
			UUID target = w.town(home, 0, 0, 5);
			w.town(foreign, 50, 0, 20);
			Result r = w.calculate(new P().build());
			assertEquals(foreign, r.overridingNations().get(target));
			assertEquals(Set.of(target), r.nationExtraSphereTowns().get(foreign));
			assertFalse(r.nationExtraSphereTowns().containsKey(home));
		}

		@Test
		void ownNationWinsTies() {
			World w = new World();
			UUID home = w.nation();
			UUID foreign = w.nation();
			UUID target = w.town(home, 0, 0, 10);
			w.town(foreign, 50, 0, 10);
			Result r = w.calculate(new P().build());
			assertNull(r.overridingNations().get(target));
			assertEquals(home, r.townInfluences().get(target).get(0).nationUUID());
		}

		@Test
		void tiesBetweenForeignNationsAreBrokenByUuid() {
			UUID low = UUID.fromString("00000000-0000-0000-0000-000000000001");
			UUID high = UUID.fromString("ffffffff-0000-0000-0000-000000000001");
			for (int attempt = 0; attempt < 2; attempt++) {
				// Insert in both orders; the result must not depend on input order.
				List<TownSnapshot> towns = new ArrayList<>();
				UUID target = UUID.randomUUID();
				towns.add(new TownSnapshot(target, WORLD, 0, 0, null, 0, 0, false, false));
				TownSnapshot fromLow = new TownSnapshot(UUID.randomUUID(), WORLD, 10, 0, low, 10, 0, false, false);
				TownSnapshot fromHigh = new TownSnapshot(UUID.randomUUID(), WORLD, -10, 0, high, 10, 0, false, false);
				towns.add(attempt == 0 ? fromLow : fromHigh);
				towns.add(attempt == 0 ? fromHigh : fromLow);
				Map<UUID, NationSnapshot> nations = Map.of(
						low, new NationSnapshot(low, 10, 0, Set.of(), Set.of()),
						high, new NationSnapshot(high, 10, 0, Set.of(), Set.of()));
				Result r = new InfluenceCalculator(new P().build(), towns, nations).calculate();
				assertEquals(low, r.overridingNations().get(target));
			}
		}

		@Test
		void ownTownsInsideOwnSphereAreNotListedAsExtra() {
			World w = new World();
			UUID n = w.nation();
			w.town(n, 0, 0, 10);
			w.town(n, 10, 0, 10);
			Result r = w.calculate(new P().build());
			assertTrue(r.overridingNations().isEmpty());
			assertTrue(r.nationExtraSphereTowns().isEmpty());
		}

		@Test
		void emptyInputGivesEmptyResult() {
			Result r = new InfluenceCalculator(new P().build(), List.of(), Map.of()).calculate();
			assertTrue(r.townInfluences().isEmpty());
			assertTrue(r.overridingNations().isEmpty());
			assertTrue(r.nationExtraSphereTowns().isEmpty());
		}
	}

	/*
	 * The spatial index must give exactly the same answer as checking every pair of towns.
	 */

	@Test
	void matchesBruteForceOnRandomWorld() {
		Random random = new Random(12345);
		P p = new P();
		p.maxRange = 300;
		Params params = p.build();

		World w = new World();
		List<UUID> nationList = new ArrayList<>();
		for (int i = 0; i < 8; i++)
			nationList.add(w.nation());
		for (int i = 0; i < 400; i++) {
			UUID nation = random.nextInt(10) == 0 ? null : nationList.get(random.nextInt(nationList.size()));
			String world = random.nextInt(5) == 0 ? "world_nether" : WORLD;
			w.town(nation, world, random.nextInt(4000) - 2000, random.nextInt(4000) - 2000,
					1 + random.nextInt(30), 0, false, false);
		}
		Result r = w.calculate(params);

		for (TownSnapshot target : w.towns) {
			Map<UUID, Integer> expected = new HashMap<>();
			for (TownSnapshot source : w.towns) {
				if (source.nationUUID() == null || !source.world().equals(target.world()))
					continue;
				if (Math.hypot(source.x() - target.x(), source.z() - target.z()) <= params.maxRange())
					expected.merge(source.nationUUID(), source.residents(), Integer::sum);
			}
			assertEquals(expected, influenceMap(r, target.uuid()), "town " + target.uuid());
		}
	}
}
