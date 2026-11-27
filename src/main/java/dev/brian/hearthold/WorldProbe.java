package dev.brian.hearthold;

import dev.brian.hearthold.core.RoomScanner;
import dev.brian.hearthold.core.RoomScanner.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * {@link RoomScanner.World} over a live server level. Only reads already-loaded chunks: a cell in an
 * unloaded chunk reads as open sky, so the scan fails instead of loading terrain.
 */
public final class WorldProbe implements RoomScanner.World {
	private final ServerLevel level;
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
	private long cachedChunkKey = Long.MIN_VALUE;
	private LevelChunk cachedChunk;

	public WorldProbe(ServerLevel level) {
		this.level = level;
	}

	/** Scans the room around the bed whose head is at {@code head}. */
	public static RoomScanner.Result scanBed(ServerLevel level, BlockPos head) {
		return RoomScanner.scan(new WorldProbe(level), head.getX(), head.getY(), head.getZ());
	}

	private LevelChunk chunk(int x, int z) {
		int cx = x >> 4, cz = z >> 4;
		long key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
		if (key != cachedChunkKey) {
			cachedChunkKey = key;
			cachedChunk = level.getChunkSource().getChunkNow(cx, cz);
		}
		return cachedChunk;
	}

	private boolean loaded(int x, int y, int z) {
		return y >= level.getMinY() && y <= level.getMaxY() && chunk(x, z) != null;
	}

	@Override
	public Cell cell(int x, int y, int z) {
		if (!loaded(x, y, z)) return Cell.OPEN;
		cursor.set(x, y, z);
		return classify(chunk(x, z).getBlockState(cursor), level, cursor);
	}

	@Override
	public boolean seesSky(int x, int y, int z) {
		if (!loaded(x, y, z)) return true;
		return level.canSeeSky(cursor.set(x, y, z));
	}

	@Override
	public int blockLight(int x, int y, int z) {
		if (!loaded(x, y, z)) return 0;
		return level.getBrightness(LightLayer.BLOCK, cursor.set(x, y, z));
	}

	/** Beds, doors/fence gates, walls (anything with a collision box taller than a carpet), else open. */
	public static Cell classify(BlockState state, BlockGetter getter, BlockPos pos) {
		if (state.getBlock() instanceof AbstractBedBlock) {
			return state.getValue(AbstractBedBlock.PART) == BedPart.HEAD ? Cell.BED_HEAD : Cell.BED_FOOT;
		}
		if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock) return Cell.DOOR;
		VoxelShape shape = state.getCollisionShape(getter, pos);
		if (!shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.25) return Cell.SOLID;
		return Cell.OPEN;
	}
}
