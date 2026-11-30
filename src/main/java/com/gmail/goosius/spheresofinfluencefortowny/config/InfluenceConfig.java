package com.gmail.goosius.spheresofinfluencefortowny.config;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.configuration.ConfigurationSection;

import com.gmail.goosius.spheresofinfluencefortowny.influence.InfluenceCalculator.Params;

/**
 * Settings read from the plugin's config.yml (a standard Bukkit configuration).
 *
 * Values are read once, when the config is loaded or reloaded, into this immutable record.
 * A value which is missing or cannot be read falls back to its default, and a warning is
 * collected in {@link #problems()} so the plugin can log it.
 */
public record InfluenceConfig(
		int cycleIntervalMinutes,
		double maxRange,
		double dropOffIncrementRange,
		double dropOffExponent,
		double perSourceTownResident,
		double perSourceTownClaim,
		double perSourceNationResident,
		double perSourceNationClaim,
		double capitalMultiplier,
		double neutralMultiplier,
		double sourceTownIsTargetTownMultiplier,
		double sameNationMultiplier,
		double alliedMultiplier,
		double enemiedMultiplier,
		List<String> problems) {

	public static final InfluenceConfig DEFAULTS = new InfluenceConfig(7, 3000, 200, 1, 1, 0.05, 0.01, 0.0005,
			1.4, 0.2, 2, 1.5, 1.2, 0.4, List.of());

	public InfluenceConfig {
		problems = List.copyOf(problems);
	}

	/**
	 * Read the settings from a configuration, using {@link #DEFAULTS} for anything missing or invalid.
	 * Numbers may be stored either as YAML numbers or as quoted strings.
	 */
	public static InfluenceConfig read(ConfigurationSection config) {
		Reader r = new Reader(config);
		InfluenceConfig d = DEFAULTS;
		int interval = (int) Math.round(r.number("cycle.interval_minutes", d.cycleIntervalMinutes()));
		return new InfluenceConfig(
				Math.max(1, interval),
				r.number("influence_distance.max_range", d.maxRange()),
				r.number("influence_distance.power_drop_off_increment_range", d.dropOffIncrementRange()),
				r.number("influence_distance.power_drop_off_exponent", d.dropOffExponent()),
				r.number("influence_power.additions.per_source_town_resident", d.perSourceTownResident()),
				r.number("influence_power.additions.per_source_town_claim", d.perSourceTownClaim()),
				r.number("influence_power.additions.per_source_nation_resident", d.perSourceNationResident()),
				r.number("influence_power.additions.per_source_nation_claim", d.perSourceNationClaim()),
				r.number("influence_power.multipliers.fixed.source_town_is_nation_capital", d.capitalMultiplier()),
				r.number("influence_power.multipliers.fixed.source_town_is_neutral", d.neutralMultiplier()),
				r.number("influence_power.multipliers.dynamic.source_town_is_target_town", d.sourceTownIsTargetTownMultiplier()),
				r.number("influence_power.multipliers.dynamic.source_nation_is_target_town_nation", d.sameNationMultiplier()),
				r.number("influence_power.multipliers.dynamic.source_nation_is_allied_to_target_town_nation", d.alliedMultiplier()),
				r.number("influence_power.multipliers.dynamic.source_nation_is_enemied_by_target_town_nation", d.enemiedMultiplier()),
				r.problems);
	}

	/**
	 * The subset of settings used by the influence calculation.
	 */
	public Params toParams() {
		return new Params(maxRange, dropOffIncrementRange, dropOffExponent,
				perSourceTownResident, perSourceTownClaim, perSourceNationResident, perSourceNationClaim,
				capitalMultiplier, neutralMultiplier,
				sourceTownIsTargetTownMultiplier, sameNationMultiplier, alliedMultiplier, enemiedMultiplier);
	}

	private static final class Reader {
		private final ConfigurationSection config;
		private final List<String> problems = new ArrayList<>();

		Reader(ConfigurationSection config) {
			this.config = config;
		}

		double number(String path, double fallback) {
			Object raw = config.get(path);
			if (raw instanceof Number n && Double.isFinite(n.doubleValue()))
				return n.doubleValue();
			if (raw instanceof String s) {
				try {
					double parsed = Double.parseDouble(s.trim());
					if (Double.isFinite(parsed))
						return parsed;
				} catch (NumberFormatException ignored) {
					// Reported below.
				}
			}
			if (raw != null)
				problems.add("Invalid value '" + raw + "' for " + path + ", using " + fallback);
			return fallback;
		}
	}
}
