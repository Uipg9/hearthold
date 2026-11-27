package dev.brian.hearthold.core;

/** Settlement size. Reaching a new tier for the first time brings an immigrant (a free villager). */
public enum Tier {
	HAMLET("Hamlet", 0, null),
	VILLAGE("Village", 5, Thought.PRIDE_VILLAGE),
	TOWN("Town", 10, Thought.PRIDE_TOWN),
	CITY("City", 20, Thought.PRIDE_CITY);

	private final String label;
	private final int minCitizens;
	private final Thought pride;

	Tier(String label, int minCitizens, Thought pride) {
		this.label = label;
		this.minCitizens = minCitizens;
		this.pride = pride;
	}

	public String label() {
		return label;
	}

	public int minCitizens() {
		return minCitizens;
	}

	/** Mood thought every citizen gets at this tier, or null. */
	public Thought pride() {
		return pride;
	}

	/** The next tier, or null at the top. */
	public Tier next() {
		return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
	}

	public static Tier of(int citizens) {
		Tier best = HAMLET;
		for (Tier t : values()) {
			if (citizens >= t.minCitizens) best = t;
		}
		return best;
	}
}
