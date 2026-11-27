package dev.brian.hearthold;

import dev.brian.hearthold.core.DailyUpdate;
import dev.brian.hearthold.core.FoodPlan;
import dev.brian.hearthold.core.Housing;
import dev.brian.hearthold.core.Job;
import dev.brian.hearthold.core.Memory;
import dev.brian.hearthold.core.Needs;
import dev.brian.hearthold.core.RoomScanner;
import dev.brian.hearthold.core.Taxes;
import dev.brian.hearthold.core.Thought;
import dev.brian.hearthold.core.Tier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

/** Dawn update: census, houses, food, mood, taxes, leaving. */
public final class DailyProcessor {
	private DailyProcessor() {}

	/** How often (ticks) to check whether a new day has dawned. */
	public static final int CHECK_INTERVAL = 100;
	/** Without a marked treasury, the first chest/barrel within this many blocks of the center is used. */
	public static final int TREASURY_SEARCH_RADIUS = 3;

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % CHECK_INTERVAL == 0) tick(server);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			VillageService.deliverPendingImmigrants(handler.getPlayer()));
	}

	/** True when the center and all four corners of the village box are loaded and entity-ticking. */
	private static boolean fullyTicking(ServerLevel level, Village v) {
		BlockPos c = v.center;
		int r = Village.RADIUS;
		return level.isPositionEntityTicking(c)
			&& level.isPositionEntityTicking(c.offset(-r, 0, -r))
			&& level.isPositionEntityTicking(c.offset(r, 0, -r))
			&& level.isPositionEntityTicking(c.offset(-r, 0, r))
			&& level.isPositionEntityTicking(c.offset(r, 0, r));
	}

	private static void tick(MinecraftServer server) {
		ServerLevel level = server.overworld();
		VillageData data = VillageData.get(server);
		long day = VillageService.day(server);
		for (Village v : data.all()) {
			// The clock was moved back (/time set): resume counting from today.
			if (v.lastProcessedDay > day) {
				v.lastProcessedDay = day - 1;
				data.setDirty();
			}
			if (v.lastProcessedDay >= day) continue;
			// Partly loaded villages are frozen (no catch-up): a half-loaded census would wrongly starve/evict.
			if (!fullyTicking(level, v)) continue;
			if (v.lastProcessedDay >= 0) {
				try {
					processVillage(server, v, day);
				} catch (RuntimeException e) {
					Hearthold.LOGGER.error("Dawn update failed for village {}", v.name, e);
				}
			}
			v.lastProcessedDay = day;
			data.setDirty();
		}
	}

	/** Runs one dawn for {@code v} right now. Does not touch {@code lastProcessedDay}. */
	public static void processVillage(MinecraftServer server, Village v, long day) {
		ServerLevel level = server.overworld();
		VillageData data = VillageData.get(server);
		ServerPlayer owner = server.getPlayerList().getPlayer(v.owner);

		// 1. Census: enroll newborns, then find the citizens standing in the village.
		List<Villager> inside = VillageService.villagersIn(level, v);
		for (Villager villager : inside) {
			if (villager.isBaby() && CitizenTag.of(villager) == null) {
				VillageService.register(v, villager, day, "was born in the village");
			}
		}
		Map<UUID, Villager> byId = new HashMap<>();
		for (Villager villager : inside) {
			CitizenTag tag = CitizenTag.of(villager);
			if (tag != null && tag.owner().equals(v.owner) && v.citizens.containsKey(tag.citizen())) {
				byId.putIfAbsent(tag.citizen(), villager);
			}
		}
		Map<Citizen, Villager> present = new LinkedHashMap<>();
		for (Citizen c : v.citizens.values()) {
			Villager villager = byId.get(c.id);
			if (villager == null) continue;
			present.put(c, villager);
			c.seen = true;
			v.jobsUnlocked = true;
		}

		// 2. Village-wide facts: golem, fields, granary.
		boolean golem = !level.getEntitiesOfClass(IronGolem.class, box(v),
			g -> g.isAlive() && v.contains(g.blockPosition())).isEmpty();
		v.farmland = countPlantedFarmland(level, v);
		Container treasury = treasury(level, v);
		List<Container> granary = granary(level, v, treasury);
		int granaryNutrition = 0;
		for (Container c : granary) granaryNutrition += nutritionIn(c);
		FoodPlan.Plan plan = FoodPlan.plan(present.size(), FoodPlan.fieldSupport(v.farmland), granaryNutrition);
		takeFood(granary, plan.nutritionToTake());
		int fed = plan.fedByFields() + plan.fromGranary();

		// 3. Each citizen: housing, job, food, mood.
		Map<BlockPos, RoomScanner.Result> rooms = new HashMap<>();
		Map<Citizen, DailyUpdate.Result> results = new LinkedHashMap<>();
		Map<Citizen, Job> jobs = new HashMap<>();
		int index = 0;
		int hungry = 0;
		for (Map.Entry<Citizen, Villager> e : present.entrySet()) {
			Citizen c = e.getKey();
			Villager villager = e.getValue();

			Housing before = c.housing;
			Optional<GlobalPos> home = villager.getBrain().getMemory(MemoryModuleType.HOME);
			if (home.isEmpty() || home.get().dimension() != Level.OVERWORLD) {
				c.housing = Housing.NONE;
				c.homeProblem = "No bed claimed";
			} else {
				RoomScanner.Result room = rooms.computeIfAbsent(home.get().pos().immutable(),
					pos -> WorldProbe.scanBed(level, pos));
				c.housing = room.housing();
				c.homeProblem = room.problem();
			}
			if (!before.housed() && c.housing.housed()) c.memories.add(Memory.of(Thought.NEW_HOME, day));

			Job job = jobOf(villager);
			jobs.put(c, job);
			c.profession = VillageService.professionName(villager);
			c.level = villager.getVillagerData().level();
			c.child = villager.isBaby();

			if (index++ < fed) {
				c.hungryDays = 0;
			} else {
				c.hungryDays++;
				hungry++;
			}

			Needs needs = new Needs(c.housing, c.hungryDays, job, v.taxRate, v.tier(), golem, c.child);
			DailyUpdate.Result r = DailyUpdate.run(c.mood, c.unhappyDays, c.memories, needs, day);
			c.mood = r.mood();
			c.unhappyDays = r.unhappyDays();
			c.onStrike = r.onStrike();
			c.memories = new ArrayList<>(r.memories());
			c.lastThoughts = new ArrayList<>(r.thoughts().stream()
				.sorted(Comparator.comparingInt(Thought::mood).reversed())
				.map(Thought::line)
				.toList());
			results.put(c, r);
			if (r.onStrike()) {
				level.sendParticles(ParticleTypes.ANGRY_VILLAGER, villager.getX(), villager.getY() + 2.0, villager.getZ(),
					5, 0.3, 0.3, 0.3, 0.0);
			}
		}

		// 4. Taxes.
		double total = 0;
		Map<Citizen, Double> owedBy = new LinkedHashMap<>();
		for (Map.Entry<Citizen, DailyUpdate.Result> e : results.entrySet()) {
			Citizen c = e.getKey();
			double owed = Taxes.owed(e.getValue().band(), c.level, v.taxRate, jobs.get(c));
			owedBy.put(c, owed);
			total += owed;
		}
		Taxes.Split split = Taxes.split(total, v.taxCarry);
		// Credit the whole emeralds actually paid in proportion to each share; the rounding rest goes to the first payer.
		if (split.whole() > 0 && total > 0) {
			int credited = 0;
			Citizen first = null;
			for (Map.Entry<Citizen, Double> e : owedBy.entrySet()) {
				if (e.getValue() <= 0) continue;
				if (first == null) first = e.getKey();
				int share = (int) Math.floor(split.whole() * e.getValue() / total);
				e.getKey().taxesPaid += share;
				credited += share;
			}
			if (first != null) first.taxesPaid += split.whole() - credited;
		}
		v.taxCarry = split.carry();
		v.pendingEmeralds += split.whole();
		v.incomeYesterday = split.whole();
		v.taxesTotal += split.whole();
		if (split.whole() > 0 && !v.taxesUnlocked) {
			v.taxesUnlocked = true;
			v.log(day, "The first taxes were paid.");
		}
		if (v.pendingEmeralds > 0) {
			if (treasury == null) {
				if (owner != null) {
					owner.sendSystemMessage(VillageService.error(
						"No treasury chest! Put a chest next to the village center or mark one with the Steward's Rod."));
				}
			} else {
				v.pendingEmeralds = deliver(treasury, v.pendingEmeralds);
			}
		}

		// 5. Leaving.
		int strikers = 0;
		for (Map.Entry<Citizen, DailyUpdate.Result> e : results.entrySet()) {
			Citizen c = e.getKey();
			if (e.getValue().onStrike()) strikers++;
			if (!e.getValue().leaves()) continue;
			Villager villager = present.get(c);
			v.log(day, c.name + " left the village, unhappy.");
			v.citizens.remove(c.id);
			for (Citizen other : present.keySet()) {
				if (other != c && v.citizens.containsKey(other.id)) other.memories.add(Memory.of(Thought.NEIGHBOUR_LEFT, day));
			}
			for (var poi : Villager.POI_MEMORIES.keySet()) {
				villager.releasePoi(poi);
				villager.getBrain().eraseMemory(poi);
			}
			level.sendParticles(ParticleTypes.POOF, villager.getX(), villager.getY() + 1.0, villager.getZ(),
				20, 0.4, 0.6, 0.4, 0.02);
			CitizenTag.clear(villager);
			villager.discard();
			if (owner != null) {
				owner.sendSystemMessage(VillageService.error(c.name + " was unhappy for too long and left " + v.name + "."));
			}
		}

		// 6. Tier up: an immigrant arrives the first time a tier is reached.
		Tier tier = v.tier();
		if (tier.ordinal() > v.highestTier.ordinal()) {
			v.highestTier = tier;
			v.log(day, v.name + " grew into a " + tier.label() + "!");
			if (owner != null) {
				VillageService.giveOrDrop(owner, VillageService.newCitizenItem(owner, v, "immigrated as the village grew"));
				owner.sendSystemMessage(VillageService.info(v.name + " grew into a " + tier.label()
					+ "! A new villager wants to join: you got their item."));
			} else {
				v.pendingImmigrants++;
			}
		}
		if (owner != null) VillageService.deliverPendingImmigrants(owner);

		// 7. Morning report.
		if (owner != null) {
			owner.sendSystemMessage(VillageService.info("Dawn in " + v.name + ": " + v.citizens.size() + " citizens, +"
				+ split.whole() + " emeralds, " + hungry + " hungry, " + strikers + " on strike."));
			LedgerBook.refresh(owner, v);
		}
		data.setDirty();
	}

	public static Job jobOf(Villager villager) {
		if (villager.isBaby()) return Job.EXEMPT;
		var profession = villager.getVillagerData().profession();
		if (profession.is(VillagerProfession.NITWIT)) return Job.EXEMPT;
		if (profession.is(VillagerProfession.NONE)) return Job.JOBLESS;
		return Job.WORKING;
	}

	private static AABB box(Village v) {
		BlockPos c = v.center;
		return new AABB(c.getX() - Village.RADIUS, c.getY() - Village.HEIGHT, c.getZ() - Village.RADIUS,
			c.getX() + Village.RADIUS + 1, c.getY() + Village.HEIGHT + 1, c.getZ() + Village.RADIUS + 1);
	}

	/** Loaded chunks overlapping the square of {@code radius} around {@code center}. Never loads chunks. */
	private static List<LevelChunk> loadedChunks(ServerLevel level, BlockPos center, int radius) {
		List<LevelChunk> chunks = new ArrayList<>();
		for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
			for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk != null) chunks.add(chunk);
			}
		}
		return chunks;
	}

	/** Farmland with a crop on top, inside the village, in loaded chunks only. */
	public static int countPlantedFarmland(ServerLevel level, Village v) {
		int minY = v.center.getY() - Village.HEIGHT, maxY = v.center.getY() + Village.HEIGHT;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int count = 0;
		for (LevelChunk chunk : loadedChunks(level, v.center, Village.RADIUS)) {
			LevelChunkSection[] sections = chunk.getSections();
			int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
			for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
				int idx = chunk.getSectionIndexFromSectionY(sy);
				if (idx < 0 || idx >= sections.length) continue;
				LevelChunkSection section = sections[idx];
				if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(Blocks.FARMLAND))) continue;
				for (int ly = 0; ly < 16; ly++) {
					int y = (sy << 4) + ly;
					if (y < minY || y > maxY) continue;
					for (int lx = 0; lx < 16; lx++) {
						for (int lz = 0; lz < 16; lz++) {
							if (!section.getBlockState(lx, ly, lz).is(Blocks.FARMLAND)) continue;
							pos.set(baseX + lx, y, baseZ + lz);
							if (!v.contains(pos)) continue;
							BlockState above = chunk.getBlockState(pos.move(0, 1, 0));
							if (above.is(BlockTags.CROPS) || above.getBlock() instanceof CropBlock
								|| above.getBlock() instanceof StemBlock) {
								count++;
							}
						}
					}
				}
			}
		}
		return count;
	}

	/** Chests and barrels within {@link FoodPlan#GRANARY_RADIUS} of the center (loaded chunks only). */
	public static List<Container> granary(ServerLevel level, Village v) {
		return granary(level, v, treasury(level, v));
	}

	/** The granary without the treasury (or either half of a double-chest treasury). */
	public static List<Container> granary(ServerLevel level, Village v, Container treasury) {
		List<Container> found = new ArrayList<>();
		for (BlockEntity be : storageNear(level, v.center, FoodPlan.GRANARY_RADIUS, Integer.MAX_VALUE)) {
			Container c = (Container) be;
			if (treasury != null && (c == treasury || treasury instanceof CompoundContainer cc && cc.contains(c))) continue;
			found.add(c);
		}
		return found;
	}

	private static List<BlockEntity> storageNear(ServerLevel level, BlockPos center, int radius, int limit) {
		List<BlockEntity> found = new ArrayList<>();
		for (LevelChunk chunk : loadedChunks(level, center, radius)) {
			for (BlockEntity be : chunk.getBlockEntities().values()) {
				if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) || be.isRemoved()) continue;
				BlockPos p = be.getBlockPos();
				if (Math.abs(p.getX() - center.getX()) > radius || Math.abs(p.getY() - center.getY()) > radius
					|| Math.abs(p.getZ() - center.getZ()) > radius) continue;
				found.add(be);
				if (found.size() >= limit) return found;
			}
		}
		return found;
	}

	/** Plain food villagers will eat from the granary. Golden, enchanted, bowl/bottle foods are never taken. */
	public static final Set<Item> GRANARY_FOOD = Set.of(
		Items.BREAD, Items.CARROT, Items.POTATO, Items.BAKED_POTATO, Items.BEETROOT, Items.APPLE, Items.MELON_SLICE,
		Items.SWEET_BERRIES, Items.GLOW_BERRIES, Items.PUMPKIN_PIE, Items.COOKIE, Items.DRIED_KELP,
		Items.COD, Items.COOKED_COD, Items.SALMON, Items.COOKED_SALMON, Items.BEEF, Items.COOKED_BEEF,
		Items.PORKCHOP, Items.COOKED_PORKCHOP, Items.CHICKEN, Items.COOKED_CHICKEN, Items.MUTTON, Items.COOKED_MUTTON,
		Items.RABBIT, Items.COOKED_RABBIT);

	private static int nutritionOf(ItemStack stack) {
		if (!GRANARY_FOOD.contains(stack.getItem()) || stack.has(DataComponents.USE_REMAINDER)
			|| stack.getRarity() != Rarity.COMMON) {
			return 0;
		}
		FoodProperties food = stack.get(DataComponents.FOOD);
		return food == null ? 0 : food.nutrition();
	}

	private static int nutritionIn(Container c) {
		int sum = 0;
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (!s.isEmpty()) sum += nutritionOf(s) * s.getCount();
		}
		return sum;
	}

	/** Removes food until at least {@code nutrition} is taken (whole items, so it may overshoot slightly). */
	private static void takeFood(List<Container> granary, int nutrition) {
		int left = nutrition;
		for (Container c : granary) {
			if (left <= 0) return;
			boolean changed = false;
			for (int i = 0; i < c.getContainerSize() && left > 0; i++) {
				ItemStack s = c.getItem(i);
				int each = s.isEmpty() ? 0 : nutritionOf(s);
				if (each <= 0) continue;
				int take = Math.min(s.getCount(), (left + each - 1) / each);
				s.shrink(take);
				left -= take * each;
				changed = true;
			}
			if (changed) c.setChanged();
		}
	}

	/** The marked treasury if it is still a loaded container, else the first chest/barrel near the center. */
	public static Container treasury(ServerLevel level, Village v) {
		if (v.treasury != null
			&& level.getChunkSource().getChunkNow(v.treasury.getX() >> 4, v.treasury.getZ() >> 4) != null) {
			Container marked = storageOf(level, level.getBlockEntity(v.treasury));
			if (marked != null) return marked;
		}
		List<BlockEntity> near = storageNear(level, v.center, TREASURY_SEARCH_RADIUS, 1);
		return near.isEmpty() ? null : storageOf(level, near.get(0));
	}

	/** A chest (both halves if double) or barrel as a container; null for anything else. */
	private static Container storageOf(ServerLevel level, BlockEntity be) {
		if (be instanceof BarrelBlockEntity barrel && !barrel.isRemoved()) return barrel;
		if (be instanceof ChestBlockEntity chest && !chest.isRemoved()) {
			BlockState state = chest.getBlockState();
			if (state.getBlock() instanceof ChestBlock block) {
				Container both = ChestBlock.getContainer(block, state, level, chest.getBlockPos(), true);
				if (both != null) return both;
			}
			return chest;
		}
		return null;
	}

	/** Puts up to {@code count} emeralds into {@code to}; returns how many did not fit. */
	private static int deliver(Container to, int count) {
		int left = count;
		while (left > 0) {
			int batch = Math.min(left, 64);
			ItemStack rest = HopperBlockEntity.addItem(null, to, new ItemStack(Items.EMERALD, batch), null);
			int placed = batch - rest.getCount();
			left -= placed;
			if (placed == 0) break;
		}
		if (left != count) to.setChanged();
		return left;
	}
}
