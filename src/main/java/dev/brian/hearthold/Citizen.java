package dev.brian.hearthold;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.brian.hearthold.core.Housing;
import dev.brian.hearthold.core.Memory;
import dev.brian.hearthold.core.Mood;
import dev.brian.hearthold.core.Thought;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * Saved state of one citizen. The live villager entity carries a {@link CitizenTag} with the same
 * {@link #id}; Villager Pickup drops the entity UUID on capture, so the citizen id is what links them.
 */
public final class Citizen {
	private static final Codec<Memory> MEMORY_CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("thought").forGetter(m -> m.thought().name()),
		Codec.LONG.fieldOf("expires").forGetter(Memory::expiresDay)
	).apply(i, (t, e) -> new Memory(Objects.requireNonNullElse(Thought.parse(t), Thought.NEW_ARRIVAL), e)));

	public static final Codec<Citizen> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.CODEC.fieldOf("id").forGetter(c -> c.id),
		Codec.STRING.optionalFieldOf("name", "Villager").forGetter(c -> c.name),
		Codec.STRING.optionalFieldOf("profession", "Unemployed").forGetter(c -> c.profession),
		Codec.INT.optionalFieldOf("level", 1).forGetter(c -> c.level),
		Codec.INT.optionalFieldOf("mood", Mood.START).forGetter(c -> c.mood),
		Codec.INT.optionalFieldOf("unhappyDays", 0).forGetter(c -> c.unhappyDays),
		Codec.INT.optionalFieldOf("hungryDays", 0).forGetter(c -> c.hungryDays),
		Codec.BOOL.optionalFieldOf("onStrike", false).forGetter(c -> c.onStrike),
		Codec.LONG.optionalFieldOf("joinedDay", 0L).forGetter(c -> c.joinedDay),
		MEMORY_CODEC.listOf().optionalFieldOf("memories", List.of()).forGetter(c -> c.memories),
		Codec.STRING.listOf().optionalFieldOf("lastThoughts", List.of()).forGetter(c -> c.lastThoughts),
		Codec.STRING.optionalFieldOf("housing", Housing.NONE.name()).forGetter(c -> c.housing.name()),
		Codec.STRING.optionalFieldOf("homeProblem", "").forGetter(c -> c.homeProblem),
		Codec.LONG.optionalFieldOf("taxesPaid", 0L).forGetter(c -> c.taxesPaid),
		Codec.BOOL.optionalFieldOf("child", false).forGetter(c -> c.child),
		Codec.BOOL.optionalFieldOf("seen", false).forGetter(c -> c.seen)
	).apply(i, (id, name, prof, level, mood, unhappy, hungry, strike, joined, mem, thoughts, housing, problem, paid,
			child, seen) -> {
		Citizen c = new Citizen(id, name, joined);
		c.profession = prof;
		c.level = level;
		c.mood = Mood.clamp(mood);
		c.unhappyDays = unhappy;
		c.hungryDays = hungry;
		c.onStrike = strike;
		c.memories = new ArrayList<>(mem);
		c.lastThoughts = new ArrayList<>(thoughts);
		try {
			c.housing = Housing.valueOf(housing);
		} catch (IllegalArgumentException e) {
			c.housing = Housing.NONE;
		}
		c.homeProblem = problem;
		c.taxesPaid = paid;
		c.child = child;
		c.seen = seen;
		return c;
	}));

	public final UUID id;
	public String name;
	/** Display name of the profession at the last dawn ("Farmer", "Unemployed", "Nitwit", "Child"). */
	public String profession = "Unemployed";
	public int level = 1;
	public int mood = Mood.START;
	public int unhappyDays;
	public int hungryDays;
	public boolean onStrike;
	public long joinedDay;
	public List<Memory> memories = new ArrayList<>();
	/** Thought breakdown lines from the last dawn, e.g. "+8 Has a private home". */
	public List<String> lastThoughts = new ArrayList<>();
	public Housing housing = Housing.NONE;
	/** Why the home check failed at the last dawn ("" when housed). */
	public String homeProblem = "";
	public long taxesPaid;
	public boolean child;
	/** True once the villager entity has been seen in the world (placed from its item). */
	public boolean seen;

	public Citizen(UUID id, String name, long joinedDay) {
		this.id = id;
		this.name = name;
		this.joinedDay = joinedDay;
	}

	public Mood.Band band() {
		return Mood.band(mood);
	}
}
