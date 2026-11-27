package dev.brian.hearthold.core;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Checks whether a bed is inside a real house: a flood fill from the bed through open space must
 * stay small, never see the sky, touch a door and be lit. Pure: the world is behind {@link World}.
 */
public final class RoomScanner {
	private RoomScanner() {}

	/** Rooms bigger than this many open cells count as "outside" (a gap in the walls). */
	public static final int MAX_CELLS = 400;
	/** Minimum block light somewhere in the room (a torch is 14). */
	public static final int MIN_LIGHT = 7;

	public enum Cell { OPEN, SOLID, DOOR, BED_HEAD, BED_FOOT }

	public interface World {
		Cell cell(int x, int y, int z);

		boolean seesSky(int x, int y, int z);

		int blockLight(int x, int y, int z);
	}

	public record Result(boolean ok, String problem, int beds, int size) {
		public Housing housing() {
			if (!ok) return Housing.NONE;
			if (beds <= 1) return Housing.PRIVATE;
			return beds == 2 ? Housing.SHARED : Housing.CRAMPED;
		}
	}

	private static final int[][] DIRS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 }, { 0, 0, -1 } };

	private static long key(int dx, int dy, int dz) {
		return ((long) (dx + 1024) << 42) | ((long) (dy + 1024) << 21) | (dz + 1024);
	}

	/** Scans the room containing the bed head at (x, y, z). */
	public static Result scan(World w, int x, int y, int z) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<int[]> queue = new ArrayDeque<>();
		queue.add(new int[] { x, y, z });
		seen.add(key(0, 0, 0));
		boolean door = false;
		int beds = 0;
		int light = 0;
		int size = 0;
		while (!queue.isEmpty()) {
			int[] c = queue.poll();
			size++;
			if (size > MAX_CELLS) {
				return new Result(false, "Room is too big, or the walls have a gap", 0, size);
			}
			if (w.seesSky(c[0], c[1], c[2])) {
				return new Result(false, "No roof over the room, or a gap in the walls", 0, size);
			}
			if (w.cell(c[0], c[1], c[2]) == Cell.BED_HEAD) beds++;
			light = Math.max(light, w.blockLight(c[0], c[1], c[2]));
			for (int[] d : DIRS) {
				int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
				Cell n = w.cell(nx, ny, nz);
				if (n == Cell.DOOR) {
					door = true;
					continue;
				}
				if (n == Cell.SOLID) continue;
				if (seen.add(key(nx - x, ny - y, nz - z))) queue.add(new int[] { nx, ny, nz });
			}
		}
		if (!door) return new Result(false, "Room has no door", beds, size);
		if (light < MIN_LIGHT) return new Result(false, "Room is too dark (add a torch or lantern)", beds, size);
		return new Result(true, "", Math.max(1, beds), size);
	}
}
