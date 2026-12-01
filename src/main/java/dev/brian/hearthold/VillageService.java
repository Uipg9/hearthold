package dev.brian.hearthold;

import dev.brian.hearthold.core.Memory;
import dev.brian.hearthold.core.Thought;
import dev.brian.hearthold.core.VillageNames;
import dev.brian.villagerpickup.VillagerItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Server-side village operations shared by the menu, commands and events. */
public final class VillageService {
	private VillageService() {}

	public static final int STARTER_VILLAGERS = 3;
	public static final int IMMIGRANT_COST = 20;

	public static long day(MinecraftServer server) {
		return server.overworld().getOverworldClockTime() / 24000L;
	}

	public static VillageData data(MinecraftServer server) {
		return VillageData.get(server);
	}

	public static Optional<Village> villageOf(ServerPlayer p) {
		return data(p.level().getServer()).byOwner(p.getUUID());
	}

	public static Component info(String s) {
		return Component.literal("[Hearthold] ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal(s).withStyle(ChatFormatting.YELLOW));
	}

	public static Component error(String s) {
		return Component.literal("[Hearthold] ").withStyle(ChatFormatting.GOLD)
			.append(Component.literal(s).withStyle(ChatFormatting.RED));
	}

	/** Founds a village at the player's feet and hands out the starter kit. Returns the chat reply. */
	public static Component found(ServerPlayer p) {
		MinecraftServer server = p.level().getServer();
		VillageData data = data(server);
		if (data.byOwner(p.getUUID()).isPresent()) return error("You already run a village. Use /village to manage it.");
		if (p.level().dimension() != Level.OVERWORLD) return error("Villages can only be founded in the Overworld.");
		BlockPos pos = p.blockPosition();
		Optional<Village> foreign = data.foreignVillageAt(p.getUUID(), pos);
		if (foreign.isPresent()) return insideForeign(foreign.get(), "found a village");
		long day = day(server);
		String name = VillageNames.village(server.overworld().getSeed() ^ pos.asLong());
		Village v = new Village(p.getUUID(), p.getName().getString(), name, pos, day);
		v.log(day, name + " was founded by " + v.ownerName + ".");
		data.villages.put(v.owner, v);
		for (int i = 0; i < STARTER_VILLAGERS; i++) {
			giveOrDrop(p, newCitizenItem(p, v, "arrived with the steward"));
		}
		giveOrDrop(p, LedgerBook.create(server, v));
		giveOrDrop(p, StewardRod.create());
		data.setDirty();
		return info("You founded " + name + "! You got " + STARTER_VILLAGERS
			+ " villagers, the Steward's Ledger and the Steward's Rod. Build them homes!");
	}

	/**
	 * Creates a new unemployed adult citizen of {@code v} and returns it as a Villager Pickup item.
	 * The entity is never added to the world; the item restores it when placed.
	 */
	public static ItemStack newCitizenItem(ServerPlayer p, Village v, String how) {
		ServerLevel level = p.level().getServer().overworld();
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (villager == null) return ItemStack.EMPTY;
		BlockPos pos = v.center;
		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
		villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.COMMAND, null);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.NONE));
		long day = day(level.getServer());
		Citizen c = register(v, villager, day, how);
		Hearthold.LOGGER.debug("Created citizen {} for {}", c.name, v.name);
		return VillagerItem.capture(villager, level);
	}

	/** Makes the villager a citizen: tag, record, name, "fresh start" memory and a chronicle line. */
	public static Citizen register(Village v, Villager villager, long day, String how) {
		String name = villager.hasCustomName() ? villager.getCustomName().getString()
			: VillageNames.citizen(villager.getRandom().nextLong());
		if (!villager.hasCustomName()) villager.setCustomName(Component.literal(name));
		Citizen c = new Citizen(UUID.randomUUID(), name, day);
		c.child = villager.isBaby();
		c.memories.add(Memory.of(Thought.NEW_ARRIVAL, day));
		v.citizens.put(c.id, c);
		CitizenTag.set(villager, new CitizenTag(v.owner, c.id));
		v.log(day, name + " " + how + ".");
		return c;
	}

	/** Enrolls every untagged villager inside the village bounds. Returns how many joined. */
	public static int enrollNearby(ServerPlayer p) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty()) return 0;
		Village v = ov.get();
		ServerLevel level = p.level().getServer().overworld();
		long day = day(level.getServer());
		int n = 0;
		for (Villager villager : villagersIn(level, v)) {
			CitizenTag tag = CitizenTag.of(villager);
			if (tag != null && data(level.getServer()).villageOf(tag).isPresent()) continue;
			register(v, villager, day, "joined the village").seen = true;
			v.jobsUnlocked = true;
			n++;
		}
		if (n > 0) data(level.getServer()).setDirty();
		return n;
	}

	/** Loaded villagers inside the village bounds (citizens or not). */
	public static List<Villager> villagersIn(ServerLevel level, Village v) {
		BlockPos c = v.center;
		AABB box = new AABB(c.getX() - Village.RADIUS, c.getY() - Village.HEIGHT, c.getZ() - Village.RADIUS,
			c.getX() + Village.RADIUS + 1, c.getY() + Village.HEIGHT + 1, c.getZ() + Village.RADIUS + 1);
		return level.getEntitiesOfClass(Villager.class, box, e -> e.isAlive() && v.contains(e.blockPosition()));
	}

	/** Takes {@link #IMMIGRANT_COST} emeralds from the inventory and hands over a new citizen. */
	public static Component buyImmigrant(ServerPlayer p) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty()) return error("Found a village first.");
		int have = p.getInventory().countItem(Items.EMERALD);
		if (have < IMMIGRANT_COST) return error("An immigrant family costs " + IMMIGRANT_COST + " emeralds (you have " + have + ").");
		// Create the citizen first so a failed spawn never costs emeralds.
		ItemStack immigrant = newCitizenItem(p, ov.get(), "immigrated for " + IMMIGRANT_COST + " emeralds");
		if (immigrant.isEmpty()) return error("No immigrant could be found right now. Your emeralds were not taken.");
		int left = IMMIGRANT_COST;
		for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (s.is(Items.EMERALD)) {
				int take = Math.min(left, s.getCount());
				s.shrink(take);
				left -= take;
			}
		}
		giveOrDrop(p, immigrant);
		data(p.level().getServer()).setDirty();
		return info("A new villager arrived! Place them and give them a home.");
	}

	/** Hands the player every tier-up immigrant earned while they were offline. */
	public static void deliverPendingImmigrants(ServerPlayer p) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty() || ov.get().pendingImmigrants <= 0) return;
		Village v = ov.get();
		int n = v.pendingImmigrants;
		v.pendingImmigrants = 0;
		for (int i = 0; i < n; i++) {
			giveOrDrop(p, newCitizenItem(p, v, "immigrated as the village grew"));
		}
		p.sendSystemMessage(info(n == 1
			? "A new villager wants to join " + v.name + ": you got their item."
			: n + " new villagers want to join " + v.name + ": you got their items."));
		data(p.level().getServer()).setDirty();
	}

	/** Removes the named citizen (case-insensitive, first match) from the player's village. For /village dismiss. */
	public static Component dismiss(ServerPlayer p, String citizenName) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty()) return error("Found a village first.");
		Village v = ov.get();
		Citizen found = v.citizenNamed(citizenName);
		if (found == null) return error("No citizen named " + citizenName + " in " + v.name + ".");
		return dismiss(p, found.id);
	}

	/** Removes exactly this citizen from the player's village (names are not unique; the menu uses this). */
	public static Component dismiss(ServerPlayer p, UUID citizenId) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty()) return error("Found a village first.");
		Village v = ov.get();
		MinecraftServer server = p.level().getServer();
		Citizen found = v.dismiss(citizenId, day(server));
		if (found == null) return error("That citizen is no longer part of " + v.name + ".");
		for (Villager villager : villagersIn(server.overworld(), v)) {
			CitizenTag tag = CitizenTag.of(villager);
			if (tag != null && tag.owner().equals(v.owner) && tag.citizen().equals(found.id)) CitizenTag.clear(villager);
		}
		data(server).setDirty();
		return info(found.name + " was dismissed from " + v.name + ".");
	}

	public static Component setCenter(ServerPlayer p, BlockPos pos) {
		Optional<Village> ov = villageOf(p);
		if (ov.isEmpty()) return error("Found a village first.");
		if (p.level().dimension() != Level.OVERWORLD) return error("The village center must be in the Overworld.");
		Optional<Village> foreign = data(p.level().getServer()).foreignVillageAt(p.getUUID(), pos);
		if (foreign.isPresent()) return insideForeign(foreign.get(), "move your village center");
		Village v = ov.get();
		v.center = pos.immutable();
		v.log(day(p.level().getServer()), "The village center moved to " + pos.toShortString() + ".");
		data(p.level().getServer()).setDirty();
		return info("Village center set to " + pos.toShortString() + ".");
	}

	/** "You can't {action} inside {village}, {owner}'s village." */
	public static Component insideForeign(Village other, String action) {
		return error("You can't " + action + " inside " + other.name + ", " + other.ownerName + "'s village.");
	}

	public static void giveOrDrop(ServerPlayer p, ItemStack stack) {
		if (stack.isEmpty()) return;
		if (!p.getInventory().add(stack)) {
			p.level().addFreshEntity(new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack));
		}
	}

	/** "Farmer", "Unemployed", "Nitwit", or "Child". */
	public static String professionName(Villager v) {
		if (v.isBaby()) return "Child";
		var key = v.getVillagerData().profession().unwrapKey();
		if (key.isEmpty() || key.get() == VillagerProfession.NONE) return "Unemployed";
		String path = key.get().identifier().getPath();
		return Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' ');
	}
}
