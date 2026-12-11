package com.goosewaremc.spheresofinfluencefortowny.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownyObject;
import com.palmergames.bukkit.towny.object.metadata.StringDataField;

/**
 * Reads and writes the plugin's data, which is stored in Towny's town and nation metadata.
 *
 * The data is written once per hourly update, so between updates it can disagree with live Towny data
 * (e.g. a town was deleted, or joined a different nation). Where that matters, the getters check against live data.
 *
 * The setters never save the town or nation. They return true if the stored value changed, so the caller can save once.
 */
public final class DataUtils {

	/*
	 * Metadata tags
	 */

	/** On a town: the loyalty points the town holds for each nation, highest first. */
	static final String TOWN_LOYALTIES_METADATA_TAG = "spheresofinfluencefortowny_loyalties";
	/** On a town: no longer used. Held each nation's influence on the town, before loyalties replaced it. */
	static final String LEGACY_TOWN_INFLUENCES_METADATA_TAG = "spheresofinfluencefortowny_influences";
	/** On a town: the nation whose sphere of influence the town is in, if that is not the town's own nation. */
	static final String TOWN_OVERRIDING_NATION_METADATA_TAG = "spheresofinfluencefortowny_overriding_nation";
	/** On a town: present if the town has been subverted, and is occupied by its current nation. */
	static final String TOWN_OCCUPIED_METADATA_TAG = "spheresofinfluencefortowny_occupied";
	/** On an occupied town: the nation the town belonged to before it was first subverted, if it had one. */
	static final String TOWN_HOME_NATION_METADATA_TAG = "spheresofinfluencefortowny_home_nation";
	/** On a nation: the towns outside the nation which are in its sphere of influence. */
	static final String NATION_SPHERE_FOREIGN_TOWNS_METADATA_TAG = "spheresofinfluencefortowny_sphere_foreign_towns";
	/** On a nation: the number of towns in its sphere of influence. */
	static final String NATION_SPHERE_NUM_TOWNS_METADATA_TAG = "spheresofinfluencefortowny_sphere_num_towns";
	/** On a nation: the number of residents in its sphere of influence. */
	static final String NATION_SPHERE_NUM_RESIDENTS_METADATA_TAG = "spheresofinfluencefortowny_sphere_num_residents";

	private DataUtils() {}

	/*
	 * Towns
	 */

	/**
	 * Get the nation whose sphere of influence a town is in, if that is not the town's own nation.
	 *
	 * @return the overriding nation, or null if the town is in its own nation's sphere (or in no sphere).
	 */
	@Nullable
	public static Nation getOverridingNation(Town town) {
		UUID uuid = getOverridingNationUUID(town);
		if (uuid == null)
			return null;
		Nation overridingNation = TownyUniverse.getInstance().getNation(uuid);
		if (overridingNation == null)
			return null; // The nation has been deleted since the last update.
		if (overridingNation.equals(town.getNationOrNull()))
			return null; // The town has joined the overriding nation since the last update.
		return overridingNation;
	}

	/**
	 * Get the loyalty points a town holds for each nation, highest first.
	 * Nations deleted since the last update are left out.
	 */
	public static Map<Nation, Long> getNationLoyalties(Town town) {
		Map<Nation, Long> result = new LinkedHashMap<>();
		TownyUniverse universe = TownyUniverse.getInstance();
		deserializeLoyalties(read(town, TOWN_LOYALTIES_METADATA_TAG)).forEach((nationUUID, points) -> {
			Nation nation = universe.getNation(nationUUID);
			if (nation != null)
				result.put(nation, points);
		});
		return result;
	}

	/**
	 * @param loyalties nation uuid -> loyalty points, highest first. If empty, the stored value is removed.
	 */
	public static boolean setNationLoyalties(Town town, Map<UUID, Long> loyalties) {
		return write(town, TOWN_LOYALTIES_METADATA_TAG, loyalties.isEmpty() ? null : serializeLoyalties(loyalties));
	}

	/**
	 * Remove the influences stored by older versions of the plugin.
	 */
	public static boolean removeLegacyInfluences(Town town) {
		return write(town, LEGACY_TOWN_INFLUENCES_METADATA_TAG, null);
	}

	/**
	 * @return the stored overriding nation uuid, without checking it against live data.
	 */
	@Nullable
	private static UUID getOverridingNationUUID(Town town) {
		return deserializeUUID(read(town, TOWN_OVERRIDING_NATION_METADATA_TAG));
	}

	/**
	 * @param nationUUID the overriding nation, or null if the town is not overridden.
	 */
	public static boolean setOverridingNationUUID(Town town, @Nullable UUID nationUUID) {
		return write(town, TOWN_OVERRIDING_NATION_METADATA_TAG, nationUUID == null ? null : nationUUID.toString());
	}

	/**
	 * @return true if the town has been subverted, and is still occupied by its current nation.
	 */
	public static boolean isOccupied(Town town) {
		return hasOccupationData(town) && town.hasNation();
	}

	/**
	 * @return true if occupation data is stored on the town, without checking it against live data.
	 */
	public static boolean hasOccupationData(Town town) {
		return town.hasMeta(TOWN_OCCUPIED_METADATA_TAG);
	}

	/**
	 * Mark the town as occupied, with the given home nation.
	 *
	 * @param homeNationUUID the nation the town belonged to before it was first subverted, or null if it had none.
	 */
	public static boolean setOccupation(Town town, @Nullable UUID homeNationUUID) {
		boolean changed = write(town, TOWN_OCCUPIED_METADATA_TAG, "true");
		changed |= write(town, TOWN_HOME_NATION_METADATA_TAG, homeNationUUID == null ? null : homeNationUUID.toString());
		return changed;
	}

	/**
	 * Remove all occupation data from the town.
	 */
	public static boolean removeOccupation(Town town) {
		boolean changed = write(town, TOWN_OCCUPIED_METADATA_TAG, null);
		changed |= write(town, TOWN_HOME_NATION_METADATA_TAG, null);
		return changed;
	}

	/**
	 * @return the home nation of an occupied town, or null if the town is not occupied,
	 *         had no nation before it was subverted, or its home nation has been deleted.
	 */
	@Nullable
	public static Nation getHomeNation(Town town) {
		if (!isOccupied(town))
			return null;
		UUID uuid = getHomeNationUUID(town);
		return uuid == null ? null : TownyUniverse.getInstance().getNation(uuid);
	}

	/**
	 * @return the stored home nation uuid, without checking it against live data.
	 */
	@Nullable
	public static UUID getHomeNationUUID(Town town) {
		return deserializeUUID(read(town, TOWN_HOME_NATION_METADATA_TAG));
	}

	/*
	 * Nations
	 */

	/**
	 * Get the towns in a nation's sphere of influence:
	 * its own towns which are not in another nation's sphere, plus foreign towns which are in its sphere.
	 */
	public static Set<Town> getTownsInSphereOfInfluence(Nation nation) {
		Set<Town> result = new LinkedHashSet<>();
		for (Town town : new ArrayList<>(nation.getTowns()))
			if (getOverridingNation(town) == null)
				result.add(town);

		TownyUniverse universe = TownyUniverse.getInstance();
		for (UUID townUUID : getSphereForeignTownUUIDs(nation)) {
			Town town = universe.getTown(townUUID);
			if (town != null && nation.equals(getOverridingNation(town)))
				result.add(town);
		}
		return result;
	}

	/**
	 * Get the number of online players in the towns of a nation's sphere of influence. Always counted live.
	 */
	public static int getNumOnlinePlayersInSphereOfInfluence(Nation nation) {
		TownyAPI api = TownyAPI.getInstance();
		return getTownsInSphereOfInfluence(nation).stream().mapToInt(town -> api.getOnlinePlayers(town).size()).sum();
	}

	/**
	 * Get the number of foreign towns in a nation's sphere of influence, as of the last update.
	 */
	public static int getNumForeignTownsInSphereOfInfluence(Nation nation) {
		return getSphereForeignTownUUIDs(nation).size();
	}

	/**
	 * @return the stored foreign town uuids, without checking them against live data.
	 */
	private static Set<UUID> getSphereForeignTownUUIDs(Nation nation) {
		return deserializeUUIDs(read(nation, NATION_SPHERE_FOREIGN_TOWNS_METADATA_TAG));
	}

	/**
	 * @param townUUIDs the foreign towns in the nation's sphere of influence. If empty, the stored value is removed.
	 */
	public static boolean setSphereForeignTownUUIDs(Nation nation, Collection<UUID> townUUIDs) {
		return write(nation, NATION_SPHERE_FOREIGN_TOWNS_METADATA_TAG, serializeUUIDs(townUUIDs));
	}

	/**
	 * Get the number of towns in a nation's sphere of influence, as of the last update.
	 * If the nation has not been through an update yet, its own number of towns is returned.
	 */
	public static int getNumTownsInSphereOfInfluence(Nation nation) {
		Integer numTowns = deserializeInteger(read(nation, NATION_SPHERE_NUM_TOWNS_METADATA_TAG));
		return numTowns == null ? nation.getNumTowns() : numTowns;
	}

	public static boolean setNumTownsInSphereOfInfluence(Nation nation, int numTowns) {
		return write(nation, NATION_SPHERE_NUM_TOWNS_METADATA_TAG, String.valueOf(numTowns));
	}

	/**
	 * Get the number of residents in a nation's sphere of influence, as of the last update.
	 * If the nation has not been through an update yet, its own number of residents is returned.
	 */
	public static int getNumResidentsInSphereOfInfluence(Nation nation) {
		Integer numResidents = deserializeInteger(read(nation, NATION_SPHERE_NUM_RESIDENTS_METADATA_TAG));
		return numResidents == null ? nation.getNumResidents() : numResidents;
	}

	public static boolean setNumResidentsInSphereOfInfluence(Nation nation, int numResidents) {
		return write(nation, NATION_SPHERE_NUM_RESIDENTS_METADATA_TAG, String.valueOf(numResidents));
	}

	/*
	 * Serialization
	 */

	/**
	 * @return the number, or null if the text is missing or is not a whole number.
	 */
	@Nullable
	private static Integer deserializeInteger(@Nullable String text) {
		if (text == null)
			return null;
		try {
			return Integer.parseInt(text.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/**
	 * @return the loyalties in their given order, e.g. "uuid1:565501;uuid2:16701".
	 */
	static String serializeLoyalties(Map<UUID, Long> loyalties) {
		StringBuilder sb = new StringBuilder();
		loyalties.forEach((nationUUID, amount) -> {
			if (sb.length() > 0)
				sb.append(';');
			sb.append(nationUUID).append(':').append(amount);
		});
		return sb.toString();
	}

	/**
	 * The reverse of {@link #serializeLoyalties}, keeping the stored order. Malformed entries are skipped.
	 */
	static Map<UUID, Long> deserializeLoyalties(@Nullable String data) {
		Map<UUID, Long> result = new LinkedHashMap<>();
		if (data == null || data.isEmpty())
			return result;
		for (String entry : data.split(";")) {
			String[] parts = entry.split(":");
			if (parts.length != 2)
				continue;
			try {
				result.put(UUID.fromString(parts[0]), Long.parseLong(parts[1]));
			} catch (IllegalArgumentException ignored) {
				// Skip malformed entry.
			}
		}
		return result;
	}

	/**
	 * @return the UUIDs sorted and comma-separated, or null if there are none.
	 */
	@Nullable
	private static String serializeUUIDs(Collection<UUID> uuids) {
		if (uuids.isEmpty())
			return null;
		return uuids.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
	}

	/**
	 * The reverse of {@link #serializeUUIDs}. Malformed entries are skipped.
	 */
	private static Set<UUID> deserializeUUIDs(@Nullable String data) {
		Set<UUID> result = new HashSet<>();
		if (data == null || data.isBlank())
			return result;
		for (String part : data.split(",")) {
			UUID uuid = deserializeUUID(part);
			if (uuid != null)
				result.add(uuid);
		}
		return result;
	}

	/**
	 * @return the uuid, or null if the text is missing or is not a uuid.
	 */
	@Nullable
	private static UUID deserializeUUID(@Nullable String text) {
		if (text == null || text.isBlank())
			return null;
		try {
			return UUID.fromString(text.trim());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/*
	 * Reading and writing metadata
	 */

	/**
	 * @return the stored value, or null if there is none.
	 */
	@Nullable
	private static String read(TownyObject object, String key) {
		StringDataField field = object.getMetadata(key, StringDataField.class);
		return field == null ? null : field.getValue();
	}

	/**
	 * Store a value, or remove it if the value is null. Does not save the object.
	 *
	 * @return true if the stored value changed.
	 */
	private static boolean write(TownyObject object, String key, @Nullable String value) {
		if (value == null) {
			if (!object.hasMeta(key))
				return false;
			object.removeMetaData(key, false);
			return true;
		}
		if (Objects.equals(value, read(object, key)))
			return false;
		object.addMetaData(new StringDataField(key, value), false);
		return true;
	}
}
