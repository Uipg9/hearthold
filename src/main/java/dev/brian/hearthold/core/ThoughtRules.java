package dev.brian.hearthold.core;

import java.util.ArrayList;
import java.util.List;

/** Turns a citizen's needs into situational thoughts. */
public final class ThoughtRules {
	private ThoughtRules() {}

	/** Hunger becomes starvation after this many days in a row without a meal. */
	public static final int STARVING_AFTER_DAYS = 3;

	public static List<Thought> situational(Needs n) {
		List<Thought> out = new ArrayList<>();
		out.add(switch (n.housing()) {
			case PRIVATE -> Thought.PRIVATE_HOME;
			case SHARED -> Thought.SHARED_HOME;
			case CRAMPED -> Thought.CRAMPED_HOME;
			case NONE -> Thought.HOMELESS;
		});
		if (n.hungryDays() <= 0) out.add(Thought.WELL_FED);
		else if (n.hungryDays() >= STARVING_AFTER_DAYS) out.add(Thought.STARVING);
		else out.add(Thought.HUNGRY);

		if (n.job() == Job.WORKING) out.add(Thought.HAS_JOB);
		else if (n.job() == Job.JOBLESS) out.add(Thought.JOBLESS);

		if (n.job() != Job.EXEMPT) {
			if (n.taxRate() == TaxRate.LOW) out.add(Thought.LOW_TAXES);
			else if (n.taxRate() == TaxRate.HIGH) out.add(Thought.HIGH_TAXES);
		}
		if (n.golemNearby()) out.add(Thought.FEELS_SAFE);
		if (n.tier() != null && n.tier().pride() != null) out.add(n.tier().pride());
		return out;
	}
}
