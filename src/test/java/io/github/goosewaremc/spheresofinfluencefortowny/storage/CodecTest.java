package io.github.goosewaremc.spheresofinfluencefortowny.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.goosewaremc.spheresofinfluencefortowny.influence.NationInfluence;

class CodecTest {

	private static final UUID A = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID B = UUID.fromString("22222222-2222-2222-2222-222222222222");

	/*
	 * NationInfluence
	 */

	@Test
	void influencesSerializeInOrder() {
		List<NationInfluence> list = List.of(new NationInfluence(B, 122), new NationInfluence(A, 40));
		assertEquals(B + ":122;" + A + ":40", NationInfluence.serialize(list));
	}

	@Test
	void influencesRoundTrip() {
		List<NationInfluence> list = List.of(new NationInfluence(A, 5), new NationInfluence(B, 0), new NationInfluence(A, -3));
		assertEquals(list, NationInfluence.deserialize(NationInfluence.serialize(list)));
	}

	@Test
	void emptyInfluences() {
		assertEquals("", NationInfluence.serialize(List.of()));
		assertTrue(NationInfluence.deserialize("").isEmpty());
		assertTrue(NationInfluence.deserialize(null).isEmpty());
	}

	@Test
	void malformedInfluenceEntriesAreSkipped() {
		String data = "garbage;" + A + ":7;" + B + ":notanumber;not-a-uuid:4;" + B + ":1:2;" + B + ":9";
		assertEquals(List.of(new NationInfluence(A, 7), new NationInfluence(B, 9)), NationInfluence.deserialize(data));
	}

	@Test
	void legacyDecimalInfluencesAreSkipped() {
		assertEquals(List.of(new NationInfluence(B, 2)), NationInfluence.deserialize(A + ":1.5;" + B + ":2"));
	}

	/*
	 * UuidListCodec
	 */

	@Test
	void uuidListIsSortedAndCommaSeparated() {
		assertEquals(A + "," + B, UuidListCodec.encode(Set.of(B, A)));
	}

	@Test
	void emptyUuidListEncodesToNull() {
		assertNull(UuidListCodec.encode(Set.of()));
	}

	@Test
	void uuidListRoundTrip() {
		assertEquals(Set.of(A, B), UuidListCodec.decode(UuidListCodec.encode(Set.of(A, B))));
	}

	@Test
	void uuidListDecodeSkipsJunkAndWhitespace() {
		assertEquals(Set.of(A, B), UuidListCodec.decode(" " + A + " ,,nope, " + B));
		assertTrue(UuidListCodec.decode(null).isEmpty());
		assertTrue(UuidListCodec.decode("   ").isEmpty());
	}

	@Test
	void parseOrNull() {
		assertEquals(A, UuidListCodec.parseOrNull(A.toString()));
		assertNull(UuidListCodec.parseOrNull("x"));
		assertNull(UuidListCodec.parseOrNull(""));
		assertNull(UuidListCodec.parseOrNull(null));
	}
}
