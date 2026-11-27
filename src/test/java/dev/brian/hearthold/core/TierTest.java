package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TierTest {
	@Test
	void tierByPopulation() {
		assertEquals(Tier.HAMLET, Tier.of(0));
		assertEquals(Tier.HAMLET, Tier.of(4));
		assertEquals(Tier.VILLAGE, Tier.of(5));
		assertEquals(Tier.TOWN, Tier.of(10));
		assertEquals(Tier.CITY, Tier.of(20));
		assertEquals(Tier.CITY, Tier.of(500));
	}

	@Test
	void nextTierAndGoal() {
		assertEquals(Tier.VILLAGE, Tier.HAMLET.next());
		assertNull(Tier.CITY.next());
		assertEquals(5, Tier.HAMLET.next().minCitizens());
	}
}
