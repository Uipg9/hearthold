package dev.brian.hearthold.core;

/**
 * A RimWorld-style mood modifier. Situational thoughts come from a villager's current needs and are
 * recomputed every dawn; memories ({@code durationDays > 0}) are events that fade after a few days.
 */
public enum Thought {
	// Housing
	PRIVATE_HOME("Has a private home", 8, 0),
	SHARED_HOME("Shares a bedroom", -2, 0),
	CRAMPED_HOME("Cramped bedroom (3+ beds)", -6, 0),
	HOMELESS("No proper home", -12, 0),
	// Food
	WELL_FED("Well fed", 4, 0),
	HUNGRY("Hungry", -10, 0),
	STARVING("Starving", -20, 0),
	// Work
	HAS_JOB("Has a job", 4, 0),
	JOBLESS("No job", -6, 0),
	// Taxes
	LOW_TAXES("Low taxes", 6, 0),
	HIGH_TAXES("Crushing taxes", -10, 0),
	// Village
	FEELS_SAFE("An iron golem keeps watch", 3, 0),
	PRIDE_VILLAGE("Proud to live in a village", 2, 0),
	PRIDE_TOWN("Proud to live in a town", 4, 0),
	PRIDE_CITY("Proud to live in a city", 6, 0),
	// Memories
	NEW_ARRIVAL("Fresh start in a new village", 10, 3),
	NEW_HOME("Moved into a new home", 6, 2),
	SAW_DEATH("A neighbour died", -8, 3),
	NEIGHBOUR_LEFT("A neighbour left the village", -4, 2);

	private final String label;
	private final int mood;
	private final int durationDays;

	Thought(String label, int mood, int durationDays) {
		this.label = label;
		this.mood = mood;
		this.durationDays = durationDays;
	}

	public String label() {
		return label;
	}

	public int mood() {
		return mood;
	}

	/** Days a memory lasts; 0 for situational thoughts. */
	public int durationDays() {
		return durationDays;
	}

	public boolean isMemory() {
		return durationDays > 0;
	}

	/** "+8 Has a private home" / "-12 No proper home". */
	public String line() {
		return (mood >= 0 ? "+" : "") + mood + " " + label;
	}

	/** Lenient lookup for saved data; null if unknown (e.g. removed in a later version). */
	public static Thought parse(String name) {
		try {
			return valueOf(name);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
