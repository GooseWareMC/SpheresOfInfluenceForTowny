package io.github.goosewaremc.spheresofinfluencefortowny.storage;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import io.github.goosewaremc.spheresofinfluencefortowny.influence.NationInfluence;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownyObject;
import com.palmergames.bukkit.towny.object.metadata.StringDataField;

/**
 * Stores the results of the last influence calculation in Towny's town and nation metadata.
 *
 * Only the recalculation cycle writes here; everything else just reads. Setters never save
 * the object, they only report whether the stored value changed, so the caller can save once.
 */
public final class InfluenceStore {

	/** All nation influences on the town, highest first. */
	static final String TOWN_INFLUENCES = "spheresofinfluencefortowny_nationinfluences";
	/** The nation whose sphere the town is in, when that is not the town's own nation. */
	static final String TOWN_OVERRIDING_NATION = "spheresofinfluencefortowny_overridingnation";
	/** Towns outside the nation which are in its sphere. */
	static final String NATION_EXTRA_SPHERE_TOWNS = "spheresofinfluencefortowny_extraspheretowns";

	private InfluenceStore() {}

	public static List<NationInfluence> getNationInfluences(Town town) {
		return NationInfluence.deserialize(read(town, TOWN_INFLUENCES));
	}

	public static boolean setNationInfluences(Town town, List<NationInfluence> influences) {
		return write(town, TOWN_INFLUENCES, influences.isEmpty() ? null : NationInfluence.serialize(influences));
	}

	@Nullable
	public static UUID getOverridingNationUUID(Town town) {
		return UuidListCodec.parseOrNull(read(town, TOWN_OVERRIDING_NATION));
	}

	public static boolean setOverridingNationUUID(Town town, @Nullable UUID nationUUID) {
		return write(town, TOWN_OVERRIDING_NATION, nationUUID == null ? null : nationUUID.toString());
	}

	public static Set<UUID> getExtraSphereTownUUIDs(Nation nation) {
		return UuidListCodec.decode(read(nation, NATION_EXTRA_SPHERE_TOWNS));
	}

	public static boolean setExtraSphereTownUUIDs(Nation nation, Collection<UUID> townUUIDs) {
		return write(nation, NATION_EXTRA_SPHERE_TOWNS, UuidListCodec.encode(townUUIDs));
	}

	@Nullable
	private static String read(TownyObject object, String key) {
		StringDataField field = object.getMetadata(key, StringDataField.class);
		return field == null ? null : field.getValue();
	}

	/**
	 * Store a value, or remove the key when the value is null.
	 * @return true if anything changed.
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
