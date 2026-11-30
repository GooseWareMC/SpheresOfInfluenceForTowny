package com.gmail.goosius.spheresofinfluencefortowny.influence;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The amount of influence a nation has on a town.
 */
public record NationInfluence(UUID nationUUID, int amount) {

	private static final String ENTRY_SEPARATOR = ";";
	private static final String VALUE_SEPARATOR = ":";

	/**
	 * Serialize a list of influences for storage in metadata, e.g. "uuid1:122;uuid2:40".
	 */
	public static String serialize(List<NationInfluence> influences) {
		StringBuilder sb = new StringBuilder();
		for (NationInfluence influence : influences) {
			if (sb.length() > 0)
				sb.append(ENTRY_SEPARATOR);
			sb.append(influence.nationUUID()).append(VALUE_SEPARATOR)
					.append(influence.amount());
		}
		return sb.toString();
	}

	/**
	 * Deserialize a list of influences from metadata. Malformed entries are skipped.
	 */
	public static List<NationInfluence> deserialize(String data) {
		List<NationInfluence> result = new ArrayList<>();
		if (data == null || data.isEmpty())
			return result;
		for (String entry : data.split(ENTRY_SEPARATOR)) {
			String[] parts = entry.split(VALUE_SEPARATOR);
			if (parts.length != 2)
				continue;
			try {
				result.add(new NationInfluence(UUID.fromString(parts[0]), Integer.parseInt(parts[1])));
			} catch (IllegalArgumentException ignored) {
				// Skip malformed entry.
			}
		}
		return result;
	}
}
