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
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** All villages, keyed by owner. Stored with the overworld. Call {@link #setDirty()} after changes. */
public class VillageData extends SavedData {
	public static final Codec<VillageData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Village.CODEC.listOf().optionalFieldOf("villages", List.of()).forGetter(d -> List.copyOf(d.villages.values())),
		BlockPos.CODEC.listOf().optionalFieldOf("heldBeds", List.of()).forGetter(d -> List.copyOf(d.heldBeds))
	).apply(i, (villages, held) -> {
		VillageData d = new VillageData();
		for (Village v : villages) d.villages.put(v.owner, v);
		d.heldBeds.addAll(held);
		return d;
	}));

	// dataFixType must be non-null (Shopkeeper spike finding).
	public static final SavedDataType<VillageData> TYPE = new SavedDataType<>(Hearthold.id("villages"),
		VillageData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	public final Map<UUID, Village> villages = new LinkedHashMap<>();
	/** Overworld bed positions whose POI ticket BedGuard currently holds (so no villager can claim them). */
	public final Set<BlockPos> heldBeds = new LinkedHashSet<>();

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

	/** Another player's village containing {@code pos} (overworld), if any. Keeps players out of each other's villages. */
	public Optional<Village> foreignVillageAt(UUID player, BlockPos pos) {
		for (Village v : villages.values()) {
			if (!v.owner.equals(player) && v.contains(pos)) return Optional.of(v);
		}
		return Optional.empty();
	}

	public List<Village> all() {
		return new ArrayList<>(villages.values());
	}
}
