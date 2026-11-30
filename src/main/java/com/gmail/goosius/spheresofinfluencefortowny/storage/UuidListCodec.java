package com.gmail.goosius.spheresofinfluencefortowny.storage;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

/**
 * Converts a set of UUIDs to and from a comma-separated string, for storage.
 */
public final class UuidListCodec {

	private UuidListCodec() {}

	/**
	 * @return the UUIDs sorted and comma-separated, or null if there are none.
	 */
	@Nullable
	public static String encode(Collection<UUID> uuids) {
		if (uuids.isEmpty())
			return null;
		return uuids.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
	}

	/**
	 * Malformed entries are skipped.
	 */
	public static Set<UUID> decode(@Nullable String data) {
		Set<UUID> result = new HashSet<>();
		if (data == null || data.isBlank())
			return result;
		for (String part : data.split(",")) {
			UUID uuid = parseOrNull(part);
			if (uuid != null)
				result.add(uuid);
		}
		return result;
	}

	@Nullable
	public static UUID parseOrNull(@Nullable String text) {
		if (text == null || text.isBlank())
			return null;
		try {
			return UUID.fromString(text.trim());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
