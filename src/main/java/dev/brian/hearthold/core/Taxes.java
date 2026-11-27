package dev.brian.hearthold.core;

/** Daily tribute per citizen, in emeralds. Fractions carry over to the next day. */
public final class Taxes {
	private Taxes() {}

	public static final double BASE = 1.0;
	public static final double PER_LEVEL = 0.25;

	public record Split(int whole, double carry) {}

	/** Emeralds owed today. Strikers, the jobless and the exempt pay nothing. */
	public static double owed(Mood.Band band, int villagerLevel, TaxRate rate, Job job) {
		if (job != Job.WORKING || band.onStrike()) return 0.0;
		double base = BASE + PER_LEVEL * (Math.max(1, villagerLevel) - 1);
		return base * rate.multiplier() * band.taxMultiplier();
	}

	public static Split split(double owed, double carry) {
		double total = Math.max(0.0, owed) + Math.max(0.0, carry);
		int whole = (int) Math.floor(total + 1e-9);
		return new Split(whole, Math.max(0.0, total - whole));
	}
}
