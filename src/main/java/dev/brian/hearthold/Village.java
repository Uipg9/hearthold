package dev.brian.hearthold;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.brian.hearthold.core.TaxRate;
import dev.brian.hearthold.core.Tier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;

/** One player's village (overworld only). Mutable; owned by {@link VillageData}. */
public final class Village {
	/** Citizens and the census live within this horizontal radius of the center. */
	public static final int RADIUS = 48;
	/** ...and within this many blocks above/below the center. */
	public static final int HEIGHT = 32;
	public static final int MAX_CHRONICLE = 60;

	/** Small counters, grouped so the main codec stays under 16 fields. */
	private record Stats(double taxCarry, int pending, int incomeYesterday, long taxesTotal, int farmland,
			String highestTier, boolean jobsUnlocked, boolean taxesUnlocked, int pendingImmigrants) {
		static final Codec<Stats> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.DOUBLE.optionalFieldOf("taxCarry", 0.0).forGetter(Stats::taxCarry),
			Codec.INT.optionalFieldOf("pending", 0).forGetter(Stats::pending),
			Codec.INT.optionalFieldOf("incomeYesterday", 0).forGetter(Stats::incomeYesterday),
			Codec.LONG.optionalFieldOf("taxesTotal", 0L).forGetter(Stats::taxesTotal),
			Codec.INT.optionalFieldOf("farmland", 0).forGetter(Stats::farmland),
			Codec.STRING.optionalFieldOf("highestTier", Tier.HAMLET.name()).forGetter(Stats::highestTier),
			Codec.BOOL.optionalFieldOf("jobsUnlocked", false).forGetter(Stats::jobsUnlocked),
			Codec.BOOL.optionalFieldOf("taxesUnlocked", false).forGetter(Stats::taxesUnlocked),
			Codec.INT.optionalFieldOf("pendingImmigrants", 0).forGetter(Stats::pendingImmigrants)
		).apply(i, Stats::new));
	}

	public static final Codec<Village> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.CODEC.fieldOf("owner").forGetter(v -> v.owner),
		Codec.STRING.optionalFieldOf("ownerName", "").forGetter(v -> v.ownerName),
		Codec.STRING.optionalFieldOf("name", "Village").forGetter(v -> v.name),
		BlockPos.CODEC.fieldOf("center").forGetter(v -> v.center),
		BlockPos.CODEC.optionalFieldOf("treasury").forGetter(v -> Optional.ofNullable(v.treasury)),
		Codec.STRING.optionalFieldOf("taxRate", TaxRate.FAIR.name()).forGetter(v -> v.taxRate.name()),
		Codec.LONG.optionalFieldOf("foundedDay", 0L).forGetter(v -> v.foundedDay),
		Codec.LONG.optionalFieldOf("lastProcessedDay", -1L).forGetter(v -> v.lastProcessedDay),
		Stats.CODEC.optionalFieldOf("stats", new Stats(0, 0, 0, 0, 0, Tier.HAMLET.name(), false, false, 0))
			.forGetter(v -> new Stats(v.taxCarry, v.pendingEmeralds, v.incomeYesterday, v.taxesTotal, v.farmland,
				v.highestTier.name(), v.jobsUnlocked, v.taxesUnlocked, v.pendingImmigrants)),
		Citizen.CODEC.listOf().optionalFieldOf("citizens", List.of()).forGetter(v -> List.copyOf(v.citizens.values())),
		Codec.STRING.listOf().optionalFieldOf("chronicle", List.of()).forGetter(v -> v.chronicle),
		BlockPos.CODEC.listOf().optionalFieldOf("reservedBeds", List.of()).forGetter(v -> List.copyOf(v.reservedBeds))
	).apply(i, (owner, ownerName, name, center, treasury, rate, founded, last, stats, citizens, chronicle, beds) -> {
		Village v = new Village(owner, ownerName, name, center, founded);
		v.treasury = treasury.orElse(null);
		v.taxRate = TaxRate.parse(rate);
		v.lastProcessedDay = last;
		v.taxCarry = stats.taxCarry();
		v.pendingEmeralds = stats.pending();
		v.incomeYesterday = stats.incomeYesterday();
		v.taxesTotal = stats.taxesTotal();
		v.farmland = stats.farmland();
		try {
			v.highestTier = Tier.valueOf(stats.highestTier());
		} catch (IllegalArgumentException e) {
			v.highestTier = Tier.HAMLET;
		}
		v.jobsUnlocked = stats.jobsUnlocked();
		v.taxesUnlocked = stats.taxesUnlocked();
		v.pendingImmigrants = stats.pendingImmigrants();
		for (Citizen c : citizens) v.citizens.put(c.id, c);
		v.chronicle = new ArrayList<>(chronicle);
		v.reservedBeds = new LinkedHashSet<>(beds);
		return v;
	}));

	public final UUID owner;
	public String ownerName;
	public String name;
	public BlockPos center;
	/** Designated treasury container, or null to use the first container near the center. */
	public BlockPos treasury;
	public TaxRate taxRate = TaxRate.FAIR;
	public long foundedDay;
	/** Last day number the dawn update ran for; -1 = never. */
	public long lastProcessedDay = -1;
	public double taxCarry;
	/** Emeralds owed but not yet delivered (no treasury container, or it was full). */
	public int pendingEmeralds;
	public int incomeYesterday;
	public long taxesTotal;
	/** Planted farmland counted at the last dawn. */
	public int farmland;
	public Tier highestTier = Tier.HAMLET;
	public boolean jobsUnlocked;
	public boolean taxesUnlocked;
	/** Tier-up immigrants earned while the owner was offline; handed out when they are next online. */
	public int pendingImmigrants;
	/** Citizens in join order. */
	public final Map<UUID, Citizen> citizens = new LinkedHashMap<>();
	public List<String> chronicle = new ArrayList<>();
	/** Beds the steward reserved with the Steward's Rod (bed head positions). Villagers can't claim them. */
	public Set<BlockPos> reservedBeds = new LinkedHashSet<>();

	public Village(UUID owner, String ownerName, String name, BlockPos center, long foundedDay) {
		this.owner = owner;
		this.ownerName = ownerName;
		this.name = name;
		this.center = center;
		this.foundedDay = foundedDay;
	}

	public void log(long day, String text) {
		chronicle.add("Day " + day + ": " + text);
		while (chronicle.size() > MAX_CHRONICLE) chronicle.remove(0);
	}

	/** First citizen with this name (case-insensitive, trimmed), or null. Names are not unique. */
	public Citizen citizenNamed(String name) {
		for (Citizen c : citizens.values()) {
			if (c.name.equalsIgnoreCase(name.trim())) return c;
		}
		return null;
	}

	/** Removes the citizen with this id and logs it. Returns the removed citizen, or null if there was none. */
	public Citizen dismiss(UUID id, long day) {
		Citizen c = citizens.remove(id);
		if (c != null) log(day, c.name + " was dismissed.");
		return c;
	}

	public boolean contains(BlockPos pos) {
		long dx = pos.getX() - center.getX();
		long dz = pos.getZ() - center.getZ();
		return dx * dx + dz * dz <= (long) RADIUS * RADIUS && Math.abs(pos.getY() - center.getY()) <= HEIGHT;
	}

	public Tier tier() {
		return Tier.of(citizens.size());
	}
}
