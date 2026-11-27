package dev.brian.hearthold;

import java.util.ArrayList;
import java.util.Collection;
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
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

/**
 * Keeps villagers out of player beds (respawn beds + rod-reserved beds). No mixin: a villager claims a bed
 * by taking its HOME POI ticket (one per bed), so we evict any claimant and take that ticket ourselves.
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

	/**
	 * One guard pass: remember online players' respawn beds, drop remembered/reserved beds that were broken,
	 * evict villagers from protected beds and take their free tickets, release tickets of beds no longer protected.
	 */
	public static void tick(MinecraftServer server) {
		tick(server, server.getPlayerList().getPlayers());
	}

	/**
	 * {@link #tick(MinecraftServer)} with an explicit set of online players. Players not in {@code online} keep
	 * their remembered respawn bed (that is what makes it protected while they are offline). Public for tests.
	 */
	public static void tick(MinecraftServer server, Collection<ServerPlayer> online) {
		ServerLevel level = server.overworld();
		if (level == null) return;
		VillageData data = VillageData.get(server);
		PoiManager poi = level.getPoiManager();
		boolean dirty = rememberRespawnBeds(level, data, online);

		// Beds that were broken (chunk loaded, no HOME POI left) stop being reserved / remembered.
		for (Village v : data.villages.values()) {
			if (v.reservedBeds.removeIf(pos -> level.isLoaded(pos) && !poi.existsAtPosition(PoiTypes.HOME, pos))) {
				dirty = true;
			}
		}
		if (data.respawnBeds.values().removeIf(pos -> level.isLoaded(pos) && !poi.existsAtPosition(PoiTypes.HOME, pos))) {
			dirty = true;
		}

		Set<BlockPos> prot = protectedBeds(data);
		for (BlockPos pos : prot) {
			// Never touch POI data in unloaded chunks (that would read sections from disk).
			if (!level.isLoaded(pos) || !poi.existsAtPosition(PoiTypes.HOME, pos)) continue;
			evict(level, pos);
			// Take a ticket whenever one is free: first claim, after evictions, or after the bed was replaced.
			if (freeTickets(poi, pos) > 0
				&& poi.take(h -> h.is(PoiTypes.HOME), (h, p) -> p.equals(pos), pos, 1).isPresent()) {
				if (data.heldBeds.add(pos)) dirty = true;
			}
		}

		for (BlockPos pos : List.copyOf(data.heldBeds)) {
			if (!level.isLoaded(pos) || prot.contains(pos)) continue;
			// Only release when the ticket is actually taken (ours); a free ticket means someone else's
			// release or a replaced bed already gave it back, and releasing again would free another claim.
			if (poi.existsAtPosition(PoiTypes.HOME, pos) && freeTickets(poi, pos) == 0) poi.release(pos);
			data.heldBeds.remove(pos);
			dirty = true;
		}
		if (dirty) data.setDirty();
	}

	/** Free tickets of the HOME POI at {@code pos} (0 if there is none). */
	private static int freeTickets(PoiManager poi, BlockPos pos) {
		return poi.getInSquare(h -> h.is(PoiTypes.HOME), pos, 0, PoiManager.Occupancy.ANY)
			.filter(r -> r.getPos().equals(pos))
			.findFirst()
			.map(PoiRecord::getFreeTickets)
			.orElse(0);
	}

	/**
	 * Updates the remembered respawn bed of each online player: set/changed to their overworld bed head, cleared
	 * when their respawn is no longer an overworld bed. An unloaded respawn chunk leaves the entry as it is.
	 * Returns true if anything changed.
	 */
	private static boolean rememberRespawnBeds(ServerLevel level, VillageData data, Collection<ServerPlayer> online) {
		boolean dirty = false;
		for (ServerPlayer p : online) {
			ServerPlayer.RespawnConfig cfg = p.getRespawnConfig();
			BlockPos head = null;
			if (cfg != null && cfg.respawnData() != null && cfg.respawnData().dimension() == Level.OVERWORLD) {
				BlockPos pos = cfg.respawnData().pos();
				if (!level.isLoaded(pos)) continue;
				head = bedHead(level, pos);
			}
			if (head == null) {
				if (data.respawnBeds.remove(p.getUUID()) != null) dirty = true;
			} else if (!head.equals(data.respawnBeds.put(p.getUUID(), head))) {
				dirty = true;
			}
		}
		return dirty;
	}

	/** True if {@code headPos} (an overworld bed head) is a player's respawn bed or a reserved bed. */
	public static boolean isProtected(MinecraftServer server, BlockPos headPos) {
		return protectedBeds(VillageData.get(server)).contains(headPos);
	}

	/** Head positions of every remembered player respawn bed (online or not) plus every village's reserved beds. */
	static Set<BlockPos> protectedBeds(VillageData data) {
		Set<BlockPos> out = new LinkedHashSet<>(data.respawnBeds.values());
		for (Village v : data.villages.values()) out.addAll(v.reservedBeds);
		return out;
	}

	/** The head half of the bed at {@code pos}, or null if there is no bed there. */
	public static BlockPos bedHead(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof AbstractBedBlock)) return null;
		if (state.getValue(AbstractBedBlock.PART) == BedPart.HEAD) return pos.immutable();
		return pos.relative(state.getValue(AbstractBedBlock.FACING)).immutable();
	}

	/**
	 * Evicts nearby villagers that remember this bed as home: {@link Villager#releasePoi} gives back the
	 * ticket (vanilla releases the POI at the remembered pos), then the memory is erased.
	 */
	private static void evict(ServerLevel level, BlockPos pos) {
		GlobalPos home = GlobalPos.of(Level.OVERWORLD, pos);
		List<Villager> claimants = new ArrayList<>(level.getEntitiesOfClass(Villager.class,
			new AABB(pos).inflate(EVICT_RANGE),
			v -> v.getBrain().getMemory(MemoryModuleType.HOME).map(home::equals).orElse(false)));
		for (Villager v : claimants) {
			v.releasePoi(MemoryModuleType.HOME);
			v.getBrain().eraseMemory(MemoryModuleType.HOME);
		}
	}
}
