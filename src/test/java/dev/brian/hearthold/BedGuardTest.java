package dev.brian.hearthold;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BedGuardTest {
	@Test
	void skipsEvictWhenWeAlreadyHoldTheOnlyTicket() {
		assertFalse(BedGuard.needsEvict(true, 0));
	}

	@Test
	void evictsWhenNotHeldOrATicketIsFree() {
		assertTrue(BedGuard.needsEvict(false, 0));
		assertTrue(BedGuard.needsEvict(false, 1));
		assertTrue(BedGuard.needsEvict(true, 1));
	}
}
