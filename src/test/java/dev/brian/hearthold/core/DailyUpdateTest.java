package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DailyUpdateTest {
	private static final Needs GOOD = new Needs(Housing.PRIVATE, 0, Job.WORKING, TaxRate.FAIR, Tier.HAMLET, false, false);
	private static final Needs AWFUL = new Needs(Housing.NONE, 5, Job.JOBLESS, TaxRate.HIGH, Tier.HAMLET, false, false);

	@Test
	void expiredMemoriesAreDropped() {
		List<Memory> mem = new ArrayList<>(List.of(new Memory(Thought.NEW_ARRIVAL, 5), new Memory(Thought.SAW_DEATH, 12)));
		DailyUpdate.Result r = DailyUpdate.run(50, 0, mem, GOOD, 10);
		assertEquals(List.of(new Memory(Thought.SAW_DEATH, 12)), r.memories());
		assertTrue(r.thoughts().contains(Thought.SAW_DEATH));
		assertFalse(r.thoughts().contains(Thought.NEW_ARRIVAL));
	}

	@Test
	void goodLifeRaisesMoodAndNoStrike() {
		DailyUpdate.Result r = DailyUpdate.run(50, 0, List.of(), GOOD, 1);
		assertTrue(r.mood() > 50);
		assertFalse(r.onStrike());
		assertFalse(r.leaves());
		assertEquals(0, r.unhappyDays());
	}

	@Test
	void miserableVillagerStrikesThenLeaves() {
		int mood = 30;
		int unhappy = 0;
		DailyUpdate.Result r = null;
		for (int day = 1; day <= DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS; day++) {
			r = DailyUpdate.run(mood, unhappy, List.of(), AWFUL, day);
			assertTrue(r.onStrike(), "day " + day + " should be on strike");
			mood = r.mood();
			unhappy = r.unhappyDays();
		}
		assertTrue(r.leaves());
	}

	@Test
	void recoveringResetsUnhappyCounter() {
		DailyUpdate.Result r = DailyUpdate.run(60, 3, List.of(), GOOD, 1);
		assertEquals(0, r.unhappyDays());
		assertFalse(r.leaves());
	}

	@Test
	void childrenNeverLeave() {
		Needs child = new Needs(Housing.NONE, 5, Job.EXEMPT, TaxRate.HIGH, Tier.HAMLET, false, true);
		DailyUpdate.Result r = DailyUpdate.run(0, 50, List.of(), child, 1);
		assertFalse(r.leaves());
	}

	@Test
	void breakdownLinesShowSignedValues() {
		assertEquals("+8 Has a private home", Thought.PRIVATE_HOME.line());
		assertEquals("-12 No proper home", Thought.HOMELESS.line());
	}
}
