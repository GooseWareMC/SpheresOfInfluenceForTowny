package com.gmail.goosius.spheresofinfluencefortowny.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.Params;

class InfluenceConfigTest {

	private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
		YamlConfiguration config = new YamlConfiguration();
		config.loadFromString(text);
		return config;
	}

	@Test
	void bundledConfigMatchesDefaults() throws Exception {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("config.yml")) {
			assertNotNull(in, "config.yml missing from resources");
			YamlConfiguration config = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
			InfluenceConfig read = InfluenceConfig.read(config);
			assertTrue(read.problems().isEmpty(), read.problems().toString());
			assertEquals(InfluenceConfig.DEFAULTS, read);
		}
	}

	@Test
	void emptyConfigUsesDefaultsSilently() throws Exception {
		InfluenceConfig read = InfluenceConfig.read(yaml(""));
		assertEquals(InfluenceConfig.DEFAULTS, read);
		assertTrue(read.problems().isEmpty());
	}

	@Test
	void readsNumbers() throws Exception {
		InfluenceConfig read = InfluenceConfig.read(yaml("""
				cycle:
				  interval_minutes: 3
				influence_distance:
				  max_range: 1234.5
				influence_power:
				  multipliers:
				    dynamic:
				      source_nation_is_enemied_by_target_town_nation: 0
				"""));
		assertEquals(3, read.cycleIntervalMinutes());
		assertEquals(1234.5, read.maxRange());
		assertEquals(0, read.enemiedMultiplier());
		assertEquals(InfluenceConfig.DEFAULTS.alliedMultiplier(), read.alliedMultiplier());
	}

	@Test
	void readsQuotedNumbersFromOlderConfigs() throws Exception {
		// Configs written by earlier versions of the plugin store every value as a string.
		InfluenceConfig read = InfluenceConfig.read(yaml("""
				version:
				  version: '0.0.1'
				cycle:
				  interval_minutes: '10'
				influence_power:
				  additions:
				    per_source_town_claim: ' 0.25 '
				"""));
		assertEquals(10, read.cycleIntervalMinutes());
		assertEquals(0.25, read.perSourceTownClaim());
		assertTrue(read.problems().isEmpty());
	}

	@Test
	void invalidValuesFallBackToDefaultsAndAreReported() throws Exception {
		InfluenceConfig read = InfluenceConfig.read(yaml("""
				influence_distance:
				  max_range: lots
				  power_drop_off_exponent: [1, 2]
				"""));
		assertEquals(InfluenceConfig.DEFAULTS.maxRange(), read.maxRange());
		assertEquals(InfluenceConfig.DEFAULTS.dropOffExponent(), read.dropOffExponent());
		assertEquals(2, read.problems().size());
		assertTrue(read.problems().get(0).contains("influence_distance.max_range"));
	}

	@Test
	void intervalIsAtLeastOneMinute() throws Exception {
		assertEquals(1, InfluenceConfig.read(yaml("cycle:\n  interval_minutes: 0\n")).cycleIntervalMinutes());
		assertEquals(1, InfluenceConfig.read(yaml("cycle:\n  interval_minutes: -5\n")).cycleIntervalMinutes());
		assertEquals(2, InfluenceConfig.read(yaml("cycle:\n  interval_minutes: 1.6\n")).cycleIntervalMinutes());
	}

	@Test
	void toParamsMapsEveryField() throws Exception {
		InfluenceConfig c = InfluenceConfig.read(yaml("""
				influence_distance:
				  max_range: 1
				  power_drop_off_increment_range: 2
				  power_drop_off_exponent: 3
				influence_power:
				  additions:
				    per_source_town_resident: 4
				    per_source_town_claim: 5
				    per_source_nation_resident: 6
				    per_source_nation_claim: 7
				  multipliers:
				    fixed:
				      source_town_is_nation_capital: 8
				      source_town_is_neutral: 9
				    dynamic:
				      source_town_is_target_town: 10
				      source_nation_is_target_town_nation: 11
				      source_nation_is_allied_to_target_town_nation: 12
				      source_nation_is_enemied_by_target_town_nation: 13
				"""));
		assertEquals(new Params(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13), c.toParams());
	}
}
