package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TaxesTest {
	@Test
	void contentNoviceAtFairRatePaysOne() {
		assertEquals(1.0, Taxes.owed(Mood.Band.CONTENT, 1, TaxRate.FAIR, Job.WORKING), 1e-9);
	}

	@Test
	void levelRateAndMoodScale() {
		assertEquals(2.0, Taxes.owed(Mood.Band.CONTENT, 5, TaxRate.FAIR, Job.WORKING), 1e-9);
		assertEquals(1.5, Taxes.owed(Mood.Band.HAPPY, 1, TaxRate.FAIR, Job.WORKING), 1e-9);
		assertEquals(0.5, Taxes.owed(Mood.Band.CONTENT, 1, TaxRate.LOW, Job.WORKING), 1e-9);
		assertEquals(1.75, Taxes.owed(Mood.Band.CONTENT, 1, TaxRate.HIGH, Job.WORKING), 1e-9);
		assertEquals(0.5, Taxes.owed(Mood.Band.STRESSED, 1, TaxRate.FAIR, Job.WORKING), 1e-9);
	}

	@Test
	void strikersJoblessAndExemptPayNothing() {
		assertEquals(0, Taxes.owed(Mood.Band.UNHAPPY, 5, TaxRate.HIGH, Job.WORKING));
		assertEquals(0, Taxes.owed(Mood.Band.HAPPY, 5, TaxRate.HIGH, Job.JOBLESS));
		assertEquals(0, Taxes.owed(Mood.Band.HAPPY, 5, TaxRate.HIGH, Job.EXEMPT));
	}

	@Test
	void fractionsCarryOver() {
		Taxes.Split s = Taxes.split(0.75, 0.5);
		assertEquals(1, s.whole());
		assertEquals(0.25, s.carry(), 1e-9);
		Taxes.Split none = Taxes.split(0.0, 0.5);
		assertEquals(0, none.whole());
		assertEquals(0.5, none.carry(), 1e-9);
	}

	@Test
	void taxRateCycles() {
		assertEquals(TaxRate.FAIR, TaxRate.LOW.next());
		assertEquals(TaxRate.HIGH, TaxRate.FAIR.next());
		assertEquals(TaxRate.LOW, TaxRate.HIGH.next());
		assertEquals(TaxRate.FAIR, TaxRate.parse("nonsense"));
		assertEquals(TaxRate.HIGH, TaxRate.parse("high"));
	}
}
