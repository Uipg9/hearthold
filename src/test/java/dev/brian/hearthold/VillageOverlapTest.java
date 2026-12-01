package dev.brian.hearthold;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Multiplayer: one player's village actions must not reach into another player's village. */
class VillageOverlapTest {
	private final UUID alice = UUID.randomUUID();
	private final UUID bob = UUID.randomUUID();

	private VillageData data() {
		VillageData d = new VillageData();
		d.villages.put(alice, new Village(alice, "Alice", "Aliceton", new BlockPos(0, 64, 0), 0));
		return d;
	}

	@Test
	void positionInsideSomeoneElsesVillageIsForeign() {
		assertEquals("Aliceton", data().foreignVillageAt(bob, new BlockPos(10, 64, 10)).orElseThrow().name);
	}

	@Test
	void ownVillageIsNeverForeign() {
		assertTrue(data().foreignVillageAt(alice, new BlockPos(10, 64, 10)).isEmpty());
	}

	@Test
	void positionOutsideEveryVillageIsFree() {
		assertTrue(data().foreignVillageAt(bob, new BlockPos(Village.RADIUS + 1, 64, 0)).isEmpty());
		assertTrue(data().foreignVillageAt(bob, new BlockPos(0, 64 + Village.HEIGHT + 1, 0)).isEmpty());
	}
}
