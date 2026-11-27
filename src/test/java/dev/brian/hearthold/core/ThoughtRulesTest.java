package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ThoughtRulesTest {
	private static Needs needs(Housing h, int hungryDays, Job job, TaxRate rate) {
		return new Needs(h, hungryDays, job, rate, Tier.HAMLET, false, false);
	}

	@Test
	void housingThoughts() {
		assertTrue(ThoughtRules.situational(needs(Housing.PRIVATE, 0, Job.WORKING, TaxRate.FAIR)).contains(Thought.PRIVATE_HOME));
		assertTrue(ThoughtRules.situational(needs(Housing.SHARED, 0, Job.WORKING, TaxRate.FAIR)).contains(Thought.SHARED_HOME));
		assertTrue(ThoughtRules.situational(needs(Housing.CRAMPED, 0, Job.WORKING, TaxRate.FAIR)).contains(Thought.CRAMPED_HOME));
		assertTrue(ThoughtRules.situational(needs(Housing.NONE, 0, Job.WORKING, TaxRate.FAIR)).contains(Thought.HOMELESS));
	}

	@Test
	void foodThoughtsEscalate() {
		assertTrue(ThoughtRules.situational(needs(Housing.PRIVATE, 0, Job.WORKING, TaxRate.FAIR)).contains(Thought.WELL_FED));
		assertTrue(ThoughtRules.situational(needs(Housing.PRIVATE, 1, Job.WORKING, TaxRate.FAIR)).contains(Thought.HUNGRY));
		assertTrue(ThoughtRules.situational(needs(Housing.PRIVATE, ThoughtRules.STARVING_AFTER_DAYS, Job.WORKING, TaxRate.FAIR))
			.contains(Thought.STARVING));
	}

	@Test
	void jobAndTaxThoughts() {
		List<Thought> t = ThoughtRules.situational(needs(Housing.PRIVATE, 0, Job.JOBLESS, TaxRate.HIGH));
		assertTrue(t.contains(Thought.JOBLESS));
		assertTrue(t.contains(Thought.HIGH_TAXES));
		assertTrue(ThoughtRules.situational(needs(Housing.PRIVATE, 0, Job.WORKING, TaxRate.LOW)).contains(Thought.LOW_TAXES));
		// Nitwits and children neither want nor miss a job, and do not pay taxes.
		List<Thought> nitwit = ThoughtRules.situational(needs(Housing.PRIVATE, 0, Job.EXEMPT, TaxRate.HIGH));
		assertFalse(nitwit.contains(Thought.JOBLESS));
		assertFalse(nitwit.contains(Thought.HAS_JOB));
		assertFalse(nitwit.contains(Thought.HIGH_TAXES));
	}

	@Test
	void prideAndSafety() {
		Needs n = new Needs(Housing.PRIVATE, 0, Job.WORKING, TaxRate.FAIR, Tier.TOWN, true, false);
		List<Thought> t = ThoughtRules.situational(n);
		assertTrue(t.contains(Thought.FEELS_SAFE));
		assertTrue(t.contains(Thought.PRIDE_TOWN));
	}
}
