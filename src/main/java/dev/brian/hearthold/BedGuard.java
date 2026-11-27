package dev.brian.hearthold;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

/**
 * Keeps villagers out of player beds (respawn beds + rod-reserved beds). No mixin: a villager claims a bed
 * by taking its HOME POI ticket (one per bed), so we take that ticket ourselves and evict any claimant.
 */
public final class BedGuard {
	private BedGuard() {}

	public static final int INTERVAL_TICKS = 40;
	/** How far from a protected bed we look for villagers that remember it as home. */
	private static final double EVICT_RANGE = 64.0;

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % INTERVAL_TICKS == 0) tick(server);
		});
	}

	/** One guard pass: claim protected beds, evict villagers from them, release beds no longer protected. */
	public static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (level == null) return;
		VillageData data = VillageData.get(server);
		PoiManager poi = level.getPoiManager();
		Set<BlockPos> prot = protectedBeds(server);
		boolean dirty = false;

		for (BlockPos pos : prot) {
			if (!level.isLoaded(pos) || !poi.existsAtPosition(PoiTypes.HOME, pos)) continue;
			boolean evicted = evict(level, pos);
			if (!data.heldBeds.contains(pos)) {
				boolean took = poi.take(h -> h.is(PoiTypes.HOME), (h, p) -> p.equals(pos), pos, 1).isPresent();
				if (took || evicted) {
					data.heldBeds.add(pos);
					dirty = true;
				}
			}
		}

		for (BlockPos pos : List.copyOf(data.heldBeds)) {
			// Never touch POI data in unloaded chunks (that would read sections from disk).
			if (!level.isLoaded(pos)) continue;
			if (!poi.existsAtPosition(PoiTypes.HOME, pos)) {
				data.heldBeds.remove(pos); // bed broken: its ticket went with it
				dirty = true;
			} else if (!prot.contains(pos)) {
				poi.release(pos);
				data.heldBeds.remove(pos);
				dirty = true;
			}
		}
		if (dirty) data.setDirty();
	}

	/** True if {@code headPos} (an overworld bed head) is a player's respawn bed or a reserved bed. */
	public static boolean isProtected(MinecraftServer server, BlockPos headPos) {
		return protectedBeds(server).contains(headPos);
	}

	/** Head positions of every online player's overworld respawn bed plus every village's reserved beds. */
	static Set<BlockPos> protectedBeds(MinecraftServer server) {
		Set<BlockPos> out = new LinkedHashSet<>();
		ServerLevel level = server.overworld();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			ServerPlayer.RespawnConfig cfg = p.getRespawnConfig();
			if (cfg == null || cfg.respawnData() == null || cfg.respawnData().dimension() != Level.OVERWORLD) continue;
			BlockPos pos = cfg.respawnData().pos();
			if (!level.isLoaded(pos)) continue;
			BlockPos head = bedHead(level, pos);
			if (head != null) out.add(head);
		}
		for (Village v : VillageData.get(server).villages.values()) out.addAll(v.reservedBeds);
		return out;
	}

	/** The head half of the bed at {@code pos}, or null if there is no bed there. */
	public static BlockPos bedHead(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof AbstractBedBlock)) return null;
		if (state.getValue(AbstractBedBlock.PART) == BedPart.HEAD) return pos.immutable();
		return pos.relative(state.getValue(AbstractBedBlock.FACING)).immutable();
	}

	/** Erases HOME memory pointing at this bed from nearby villagers. Returns whether any was evicted. */
	private static boolean evict(ServerLevel level, BlockPos pos) {
		GlobalPos home = GlobalPos.of(Level.OVERWORLD, pos);
		List<Villager> claimants = new ArrayList<>(level.getEntitiesOfClass(Villager.class,
			new AABB(pos).inflate(EVICT_RANGE),
			v -> v.getBrain().getMemory(MemoryModuleType.HOME).map(home::equals).orElse(false)));
		for (Villager v : claimants) v.getBrain().eraseMemory(MemoryModuleType.HOME);
		return !claimants.isEmpty();
	}
}
