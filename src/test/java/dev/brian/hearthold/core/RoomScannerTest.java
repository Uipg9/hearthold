package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.brian.hearthold.core.RoomScanner.Cell;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RoomScannerTest {
	/** Tiny fake world: everything is OPEN and sees the sky unless set. */
	static final class FakeWorld implements RoomScanner.World {
		final Map<Long, Cell> cells = new HashMap<>();
		final Set<Long> roofed = new HashSet<>();
		int light = 12;

		static long key(int x, int y, int z) {
			return ((long) x & 0xFFFFF) | (((long) y & 0xFFFFF) << 20) | (((long) z & 0xFFFFF) << 40);
		}

		void set(int x, int y, int z, Cell c) {
			cells.put(key(x, y, z), c);
		}

		@Override public Cell cell(int x, int y, int z) { return cells.getOrDefault(key(x, y, z), Cell.OPEN); }
		@Override public boolean seesSky(int x, int y, int z) { return !roofed.contains(key(x, y, z)); }
		@Override public int blockLight(int x, int y, int z) { return light; }

		/** A closed box with interior x,z in [0,w) and y in [0,h); shell is SOLID; interior is roofed. */
		static FakeWorld box(int w, int h) {
			FakeWorld f = new FakeWorld();
			for (int x = -1; x <= w; x++) {
				for (int y = -1; y <= h; y++) {
					for (int z = -1; z <= w; z++) {
						boolean inside = x >= 0 && x < w && y >= 0 && y < h && z >= 0 && z < w;
						if (!inside) f.set(x, y, z, Cell.SOLID);
						else f.roofed.add(key(x, y, z));
					}
				}
			}
			return f;
		}
	}

	@Test
	void closedLitRoomWithDoorAndOneBedIsPrivate() {
		FakeWorld w = FakeWorld.box(4, 3);
		w.set(-1, 0, 1, Cell.DOOR);
		w.set(1, 0, 1, Cell.BED_HEAD);
		w.set(2, 0, 1, Cell.BED_FOOT);
		RoomScanner.Result r = RoomScanner.scan(w, 1, 0, 1);
		assertTrue(r.ok(), r.problem());
		assertEquals(1, r.beds());
		assertEquals(Housing.PRIVATE, r.housing());
	}

	@Test
	void twoAndThreeBedsAreSharedAndCramped() {
		FakeWorld w = FakeWorld.box(5, 3);
		w.set(-1, 0, 1, Cell.DOOR);
		w.set(0, 0, 0, Cell.BED_HEAD);
		w.set(0, 0, 2, Cell.BED_HEAD);
		assertEquals(Housing.SHARED, RoomScanner.scan(w, 0, 0, 0).housing());
		w.set(0, 0, 4, Cell.BED_HEAD);
		assertEquals(Housing.CRAMPED, RoomScanner.scan(w, 0, 0, 0).housing());
	}

	@Test
	void missingDoorFails() {
		FakeWorld w = FakeWorld.box(4, 3);
		w.set(1, 0, 1, Cell.BED_HEAD);
		RoomScanner.Result r = RoomScanner.scan(w, 1, 0, 1);
		assertFalse(r.ok());
		assertEquals(Housing.NONE, r.housing());
		assertTrue(r.problem().contains("door"), r.problem());
	}

	@Test
	void holeInWallLeaksOutside() {
		FakeWorld w = FakeWorld.box(4, 3);
		w.set(-1, 0, 1, Cell.DOOR);
		w.set(1, 0, 1, Cell.BED_HEAD);
		w.set(4, 1, 2, Cell.OPEN); // hole in the east wall
		RoomScanner.Result r = RoomScanner.scan(w, 1, 0, 1);
		assertFalse(r.ok());
		assertTrue(r.problem().contains("walls") || r.problem().contains("roof"), r.problem());
	}

	@Test
	void openRoofFails() {
		FakeWorld w = FakeWorld.box(4, 3);
		w.set(-1, 0, 1, Cell.DOOR);
		w.set(1, 0, 1, Cell.BED_HEAD);
		w.roofed.remove(FakeWorld.key(2, 2, 2));
		RoomScanner.Result r = RoomScanner.scan(w, 1, 0, 1);
		assertFalse(r.ok());
		assertTrue(r.problem().contains("roof"), r.problem());
	}

	@Test
	void darkRoomFails() {
		FakeWorld w = FakeWorld.box(4, 3);
		w.set(-1, 0, 1, Cell.DOOR);
		w.set(1, 0, 1, Cell.BED_HEAD);
		w.light = 0;
		RoomScanner.Result r = RoomScanner.scan(w, 1, 0, 1);
		assertFalse(r.ok());
		assertTrue(r.problem().contains("dark"), r.problem());
	}

	@Test
	void hugeSpaceIsNotARoom() {
		RoomScanner.Result r = RoomScanner.scan(new RoomScanner.World() {
			@Override public Cell cell(int x, int y, int z) { return Cell.OPEN; }
			@Override public boolean seesSky(int x, int y, int z) { return false; }
			@Override public int blockLight(int x, int y, int z) { return 15; }
		}, 0, 0, 0);
		assertFalse(r.ok());
		assertEquals(Housing.NONE, r.housing());
	}
}
