package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class MoodTest {
	@Test
	void targetIsFiftyPlusThoughtsClamped() {
		assertEquals(50, Mood.target(List.of()));
		assertEquals(58, Mood.target(List.of(Thought.PRIVATE_HOME)));
		assertEquals(0, Mood.target(List.of(Thought.STARVING, Thought.STARVING, Thought.STARVING)));
		assertEquals(100, Mood.target(List.of(Thought.NEW_ARRIVAL, Thought.NEW_ARRIVAL, Thought.NEW_ARRIVAL,
			Thought.NEW_ARRIVAL, Thought.NEW_ARRIVAL, Thought.NEW_ARRIVAL)));
	}

	@Test
	void moodDriftsTowardTargetByAtMostTheStep() {
		assertEquals(50 + Mood.DRIFT_PER_DAY, Mood.drift(50, 90));
		assertEquals(50 - Mood.DRIFT_PER_DAY, Mood.drift(50, 10));
		assertEquals(55, Mood.drift(50, 55));
		assertEquals(40, Mood.drift(40, 40));
	}

	@Test
	void bandsFollowThresholds() {
		assertEquals(Mood.Band.HAPPY, Mood.band(70));
		assertEquals(Mood.Band.CONTENT, Mood.band(69));
		assertEquals(Mood.Band.CONTENT, Mood.band(50));
		assertEquals(Mood.Band.STRESSED, Mood.band(49));
		assertEquals(Mood.Band.STRESSED, Mood.band(35));
		assertEquals(Mood.Band.UNHAPPY, Mood.band(34));
		assertTrue(Mood.Band.UNHAPPY.onStrike());
		assertFalse(Mood.Band.STRESSED.onStrike());
	}
}
