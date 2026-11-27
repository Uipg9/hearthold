package dev.brian.hearthold.core;

/** Deterministic flavour names for villages and citizens. */
public final class VillageNames {
	private VillageNames() {}

	private static final String[] PREFIX = { "Oak", "Ash", "Elm", "Willow", "Stone", "Copper", "Bright", "Mill",
		"Thorn", "Raven", "Clay", "Amber", "Fern", "Hazel", "Brook", "Wheat" };
	private static final String[] SUFFIX = { "mere", "ford", "hollow", "stead", "wick", "field", "brook", "dale",
		"haven", "crest", "bury", "ton" };
	private static final String[] CITIZENS = { "Alda", "Bram", "Cora", "Dunstan", "Edda", "Fenn", "Greta", "Hob",
		"Ilsa", "Jory", "Kestrel", "Linnet", "Marl", "Nell", "Osric", "Pim", "Quill", "Rowan", "Sorrel", "Tamsin",
		"Ulric", "Vesna", "Wren", "Yarrow", "Bertha", "Cedric", "Daisy", "Elric", "Fable", "Gideon", "Hettie",
		"Ivo", "Juniper", "Mabel", "Ned", "Odo", "Posy", "Rook", "Sage", "Tobin" };

	private static long mix(long seed) {
		long z = seed + 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	public static String village(long seed) {
		long h = mix(seed);
		return PREFIX[(int) Math.floorMod(h, (long) PREFIX.length)]
			+ SUFFIX[(int) Math.floorMod(h >>> 16, (long) SUFFIX.length)];
	}

	public static String citizen(long seed) {
		return CITIZENS[(int) Math.floorMod(mix(seed), (long) CITIZENS.length)];
	}
}
