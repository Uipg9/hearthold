package dev.brian.hearthold;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class VillageTest {
	private static Village village() {
		return new Village(UUID.randomUUID(), "Owner", "Testford", BlockPos.ZERO, 0);
	}

	private static Citizen add(Village v, String name) {
		Citizen c = new Citizen(UUID.randomUUID(), name, 0);
		v.citizens.put(c.id, c);
		return c;
	}

	@Test
	void dismissByIdRemovesExactlyThatCitizenEvenWithDuplicateNames() {
		Village v = village();
		Citizen first = add(v, "Ada");
		Citizen second = add(v, "Ada");
		assertSame(second, v.dismiss(second.id, 3));
		assertFalse(v.citizens.containsKey(second.id));
		assertTrue(v.citizens.containsKey(first.id));
		assertEquals("Day 3: Ada was dismissed.", v.chronicle.getLast());
	}

	@Test
	void dismissUnknownIdChangesNothing() {
		Village v = village();
		add(v, "Ada");
		assertNull(v.dismiss(UUID.randomUUID(), 3));
		assertEquals(1, v.citizens.size());
		assertTrue(v.chronicle.isEmpty());
	}

	@Test
	void citizenNamedIsCaseInsensitiveFirstMatch() {
		Village v = village();
		Citizen first = add(v, "Ada");
		add(v, "Ada");
		assertSame(first, v.citizenNamed(" ada "));
		assertNull(v.citizenNamed("Bob"));
	}
}
