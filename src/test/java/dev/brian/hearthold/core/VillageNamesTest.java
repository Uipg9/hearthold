package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VillageNamesTest {
	@Test
	void deterministicAndVaried() {
		assertEquals(VillageNames.village(42L), VillageNames.village(42L));
		Set<String> names = new HashSet<>();
		for (long i = 0; i < 50; i++) names.add(VillageNames.village(i * 7919L));
		assertTrue(names.size() > 10);
		assertFalse(VillageNames.citizen(1L).isBlank());
	}
}
