package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.logging.Logger;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Settings read from the plugin's config.yml.
 *
 * Values are read into static variables when the config is loaded or reloaded.
 * A value which is missing or cannot be read falls back to its default, and invalid values are logged.
 */
public final class ConfigUtil {

	private static double loyaltyDecayPercent;
	private static long loyaltyCap;
	private static boolean subversionEnabled;
	private static double subversionThreshold;
	private static double maxRange;
	private static double dropOffIncrementRange;
	private static double dropOffExponent;
	private static double perSourceTownResident;
	private static double perSourceTownClaim;
	private static double perSourceNationResident;
	private static double perSourceNationClaim;
	private static double capitalMultiplier;
	private static double neutralMultiplier;
	private static double occupiedMultiplier;
	private static double sourceTownIsTargetTownMultiplier;
	private static double sameNationMultiplier;
	private static double alliedMultiplier;
	private static double enemiedMultiplier;

	private ConfigUtil() {}

	/**
	 * Read the settings from a configuration, using the default for anything missing or invalid.
	 * Numbers may be stored either as YAML numbers or as quoted strings.
	 */
	public static void loadConfig(ConfigurationSection config, Logger logger) {
		loyaltyDecayPercent = readNumber(config, logger, "loyalty.decay_percent", 1);
		if (loyaltyDecayPercent > 100) {
			logger.warning("Invalid value '" + loyaltyDecayPercent + "' for loyalty.decay_percent (must be 100 or less), using 100");
			loyaltyDecayPercent = 100;
		}
		loyaltyCap = Math.max(1, Math.round(readNumber(config, logger, "loyalty.cap", 10_000_000)));
		if (loyaltyCap > Integer.MAX_VALUE) {
			logger.warning("Invalid value '" + loyaltyCap + "' for loyalty.cap (must be " + Integer.MAX_VALUE + " or less), using " + Integer.MAX_VALUE);
			loyaltyCap = Integer.MAX_VALUE;
		}
		subversionEnabled = readBoolean(config, logger, "subversion.enabled", true);
		subversionThreshold = readNumber(config, logger, "subversion.threshold", 50);
		if (subversionThreshold < 50) {
			logger.warning("Invalid value '" + subversionThreshold + "' for subversion.threshold (must be 50 or more), using 50");
			subversionThreshold = 50;
		} else if (subversionThreshold > 100) {
			logger.warning("Invalid value '" + subversionThreshold + "' for subversion.threshold (must be 100 or less), using 100");
			subversionThreshold = 100;
		}
		maxRange = readNumber(config, logger, "influence_distance.max_range", 3000);
		dropOffIncrementRange = readNumber(config, logger, "influence_distance.power_drop_off_increment_range", 200);
		dropOffExponent = readNumber(config, logger, "influence_distance.power_drop_off_exponent", 1);
		perSourceTownResident = readNumber(config, logger, "influence_power.additions.per_source_town_resident", 1);
		perSourceTownClaim = readNumber(config, logger, "influence_power.additions.per_source_town_claim", 0.05);
		perSourceNationResident = readNumber(config, logger, "influence_power.additions.per_source_nation_resident", 0.01);
		perSourceNationClaim = readNumber(config, logger, "influence_power.additions.per_source_nation_claim", 0.0005);
		capitalMultiplier = readNumber(config, logger, "influence_power.multipliers.fixed.source_town_is_nation_capital", 1.4);
		neutralMultiplier = readNumber(config, logger, "influence_power.multipliers.fixed.source_town_is_neutral", 0.2);
		occupiedMultiplier = readNumber(config, logger, "influence_power.multipliers.fixed.source_town_is_occupied", 0.5);
		sourceTownIsTargetTownMultiplier = readNumber(config, logger, "influence_power.multipliers.dynamic.source_town_is_target_town", 2);
		sameNationMultiplier = readNumber(config, logger, "influence_power.multipliers.dynamic.source_nation_is_target_town_nation", 1.5);
		alliedMultiplier = readNumber(config, logger, "influence_power.multipliers.dynamic.source_nation_is_allied_to_target_town_nation", 1.2);
		enemiedMultiplier = readNumber(config, logger, "influence_power.multipliers.dynamic.source_nation_is_enemied_by_target_town_nation", 0.4);
	}

	/**
	 * A true/false setting. Anything else is logged and replaced by the fallback.
	 */
	private static boolean readBoolean(ConfigurationSection config, Logger logger, String path, boolean fallback) {
		Object raw = config.get(path);
		if (raw == null)
			return fallback;
		if (raw instanceof Boolean b)
			return b;
		String text = raw.toString().trim();
		if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false"))
			return Boolean.parseBoolean(text);
		logger.warning("Invalid value '" + raw + "' for " + path + " (must be true or false), using " + fallback);
		return fallback;
	}

	/**
	 * A number setting, which must be 0 or more. Anything else is logged and replaced by the fallback.
	 */
	private static double readNumber(ConfigurationSection config, Logger logger, String path, double fallback) {
		Object raw = config.get(path);
		if (raw == null)
			return fallback;

		double value;
		if (raw instanceof Number n) {
			value = n.doubleValue();
		} else {
			try {
				value = Double.parseDouble(raw.toString().trim());
			} catch (NumberFormatException e) {
				logger.warning("Invalid value '" + raw + "' for " + path + " (not a number), using " + fallback);
				return fallback;
			}
		}

		if (!Double.isFinite(value) || value < 0) {
			logger.warning("Invalid value '" + raw + "' for " + path + " (must be 0 or more), using " + fallback);
			return fallback;
		}
		return value;
	}

	public static double getLoyaltyDecayPercent() {
		return loyaltyDecayPercent;
	}

	public static long getLoyaltyCap() {
		return loyaltyCap;
	}

	public static boolean isSubversionEnabled() {
		return subversionEnabled;
	}

	public static double getSubversionThreshold() {
		return subversionThreshold;
	}

	public static double getMaxRange() {
		return maxRange;
	}

	public static double getDropOffIncrementRange() {
		return dropOffIncrementRange;
	}

	public static double getDropOffExponent() {
		return dropOffExponent;
	}

	public static double getPerSourceTownResident() {
		return perSourceTownResident;
	}

	public static double getPerSourceTownClaim() {
		return perSourceTownClaim;
	}

	public static double getPerSourceNationResident() {
		return perSourceNationResident;
	}

	public static double getPerSourceNationClaim() {
		return perSourceNationClaim;
	}

	public static double getCapitalMultiplier() {
		return capitalMultiplier;
	}

	public static double getNeutralMultiplier() {
		return neutralMultiplier;
	}

	public static double getOccupiedMultiplier() {
		return occupiedMultiplier;
	}

	public static double getSourceTownIsTargetTownMultiplier() {
		return sourceTownIsTargetTownMultiplier;
	}

	public static double getSameNationMultiplier() {
		return sameNationMultiplier;
	}

	public static double getAlliedMultiplier() {
		return alliedMultiplier;
	}

	public static double getEnemiedMultiplier() {
		return enemiedMultiplier;
	}
}
