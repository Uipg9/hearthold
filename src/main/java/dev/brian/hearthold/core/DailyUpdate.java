package dev.brian.hearthold.core;

import java.util.ArrayList;
import java.util.List;

/** One citizen's dawn update: thoughts -> mood drift -> strike / leaving. Pure, no Minecraft code. */
public final class DailyUpdate {
	private DailyUpdate() {}

	/** An adult unhappy (on strike) this many dawns in a row packs up and leaves. */
	public static final int LEAVE_AFTER_UNHAPPY_DAYS = 4;

	public record Result(int mood, Mood.Band band, boolean onStrike, int unhappyDays, boolean leaves,
			List<Thought> thoughts, List<Memory> memories) {
	}

	public static Result run(int mood, int unhappyDays, List<Memory> memories, Needs needs, long today) {
		List<Memory> kept = new ArrayList<>();
		for (Memory m : memories) {
			if (m.expiresDay() > today) kept.add(m);
		}
		List<Thought> thoughts = new ArrayList<>(ThoughtRules.situational(needs));
		for (Memory m : kept) thoughts.add(m.thought());

		int newMood = Mood.drift(mood, Mood.target(thoughts));
		Mood.Band band = Mood.band(newMood);
		boolean strike = band.onStrike();
		int unhappy = strike ? unhappyDays + 1 : 0;
		boolean leaves = !needs.child() && unhappy >= LEAVE_AFTER_UNHAPPY_DAYS;
		return new Result(newMood, band, strike, unhappy, leaves, thoughts, kept);
	}
}
