package dev.brian.hearthold.core;

import java.util.Locale;

/** The steward's tax setting. Higher rates pay more but make villagers unhappy. */
public enum TaxRate {
	LOW("Low", 0.5),
	FAIR("Fair", 1.0),
	HIGH("High", 1.75);

	private final String label;
	private final double multiplier;

	TaxRate(String label, double multiplier) {
		this.label = label;
		this.multiplier = multiplier;
	}

	public String label() {
		return label;
	}

	public double multiplier() {
		return multiplier;
	}

	public TaxRate next() {
		return values()[(ordinal() + 1) % values().length];
	}

	/** Case-insensitive; FAIR for anything unknown. */
	public static TaxRate parse(String s) {
		if (s == null) return FAIR;
		try {
			return valueOf(s.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return FAIR;
		}
	}
}
