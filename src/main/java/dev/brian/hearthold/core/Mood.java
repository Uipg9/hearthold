package dev.brian.hearthold.core;

import java.util.Collection;

/** Mood is 0..100. It drifts toward a target (50 + all thoughts) instead of jumping, like RimWorld. */
public final class Mood {
	private Mood() {}

	public static final int BASE = 50;
	public static final int START = 50;
	public static final int DRIFT_PER_DAY = 12;

	public enum Band {
		HAPPY("Happy", 70, 1.5),
		CONTENT("Content", 50, 1.0),
		STRESSED("Stressed", 35, 0.5),
		UNHAPPY("Unhappy", 0, 0.0);

		private final String label;
		private final int min;
		private final double taxMultiplier;

		Band(String label, int min, double taxMultiplier) {
			this.label = label;
			this.min = min;
			this.taxMultiplier = taxMultiplier;
		}

		public String label() {
			return label;
		}

		public int min() {
			return min;
		}

		public double taxMultiplier() {
			return taxMultiplier;
		}

		/** Unhappy villagers refuse to work: no trading, no taxes. */
		public boolean onStrike() {
			return this == UNHAPPY;
		}
	}

	public static int clamp(int mood) {
		return Math.max(0, Math.min(100, mood));
	}

	public static int target(Collection<Thought> thoughts) {
		int sum = BASE;
		for (Thought t : thoughts) sum += t.mood();
		return clamp(sum);
	}

	public static int drift(int current, int target) {
		if (target > current) return Math.min(target, current + DRIFT_PER_DAY);
		return Math.max(target, current - DRIFT_PER_DAY);
	}

	public static Band band(int mood) {
		for (Band b : Band.values()) {
			if (mood >= b.min) return b;
		}
		return Band.UNHAPPY;
	}
}
