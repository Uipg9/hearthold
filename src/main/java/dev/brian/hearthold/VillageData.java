package dev.brian.hearthold;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** All villages, keyed by owner. Stored with the overworld. Call {@link #setDirty()} after changes. */
public class VillageData extends SavedData {
	public static final Codec<VillageData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Village.CODEC.listOf().optionalFieldOf("villages", List.of()).forGetter(d -> List.copyOf(d.villages.values())),
		BlockPos.CODEC.listOf().optionalFieldOf("heldBeds", List.of()).forGetter(d -> List.copyOf(d.heldBeds)),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, BlockPos.CODEC).optionalFieldOf("respawnBeds", Map.of())
			.forGetter(d -> Map.copyOf(d.respawnBeds))
	).apply(i, (villages, held, respawn) -> {
		VillageData d = new VillageData();
		for (Village v : villages) d.villages.put(v.owner, v);
		d.heldBeds.addAll(held);
		d.respawnBeds.putAll(respawn);
		return d;
	}));

	// dataFixType must be non-null (Shopkeeper spike finding).
	public static final SavedDataType<VillageData> TYPE = new SavedDataType<>(Hearthold.id("villages"),
		VillageData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	public final Map<UUID, Village> villages = new LinkedHashMap<>();
	/** Overworld bed positions whose POI ticket BedGuard currently holds (so no villager can claim them). */
	public final Set<BlockPos> heldBeds = new LinkedHashSet<>();
	/** Last known overworld respawn bed head per player, kept while they are offline so the bed stays protected. */
	public final Map<UUID, BlockPos> respawnBeds = new LinkedHashMap<>();

	public static VillageData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public Optional<Village> byOwner(UUID owner) {
		return Optional.ofNullable(villages.get(owner));
	}

	/** The village a citizen belongs to, if both still exist. */
	public Optional<Village> villageOf(CitizenTag tag) {
		Village v = villages.get(tag.owner());
		return v != null && v.citizens.containsKey(tag.citizen()) ? Optional.of(v) : Optional.empty();
	}

	public List<Village> all() {
		return new ArrayList<>(villages.values());
	}
}
