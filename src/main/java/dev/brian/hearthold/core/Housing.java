package dev.brian.hearthold.core;

/** How well a villager is housed, from the room around its claimed bed. */
public enum Housing {
	PRIVATE("Private room"),
	SHARED("Shared bedroom"),
	CRAMPED("Cramped bedroom"),
	NONE("No proper home");

	private final String label;

	Housing(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	public boolean housed() {
		return this != NONE;
	}
}
