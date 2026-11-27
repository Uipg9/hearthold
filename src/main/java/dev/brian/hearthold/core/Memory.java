package dev.brian.hearthold.core;

/** A remembered event; it counts toward mood until {@code expiresDay} (exclusive). */
public record Memory(Thought thought, long expiresDay) {
	public static Memory of(Thought thought, long today) {
		return new Memory(thought, today + thought.durationDays());
	}
}
