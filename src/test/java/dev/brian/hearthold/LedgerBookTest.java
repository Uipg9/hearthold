package dev.brian.hearthold;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class LedgerBookTest {
	/** CUSTOM_DATA root of a ledger, as {@link LedgerBook#create} writes it. */
	private static CompoundTag ledgerData(String owner) {
		CompoundTag t = new CompoundTag();
		if (owner != null) t.putString("owner", owner);
		CompoundTag root = new CompoundTag();
		root.put(LedgerBook.KEY, t);
		return root;
	}

	@Test
	void ownLedgerMatches() {
		UUID me = UUID.randomUUID();
		assertTrue(LedgerBook.isOwnedBy(ledgerData(me.toString()), me));
	}

	@Test
	void otherOwnersOrMissingOwnerDoNotMatch() {
		UUID me = UUID.randomUUID();
		assertFalse(LedgerBook.isOwnedBy(ledgerData(UUID.randomUUID().toString()), me));
		assertFalse(LedgerBook.isOwnedBy(ledgerData(null), me));
		assertFalse(LedgerBook.isOwnedBy(new CompoundTag(), me));
	}
}
