package dev.brian.hearthold.client;

import dev.brian.hearthold.BedGuard;
import dev.brian.hearthold.Citizen;
import dev.brian.hearthold.CitizenTag;
import dev.brian.hearthold.DailyProcessor;
import dev.brian.hearthold.Hearthold;
import dev.brian.hearthold.LedgerBook;
import dev.brian.hearthold.StewardRod;
import dev.brian.hearthold.Village;
import dev.brian.hearthold.VillageData;
import dev.brian.hearthold.VillageGui;
import dev.brian.hearthold.VillageService;
import dev.brian.hearthold.WorldProbe;
import dev.brian.hearthold.core.DailyUpdate;
import dev.brian.hearthold.core.Housing;
import dev.brian.hearthold.core.RoomScanner;
import dev.brian.hearthold.core.TaxRate;
import dev.brian.villagerpickup.ModItems;
import dev.brian.villagerpickup.StoredVillager;
import dev.brian.villagerpickup.VillagerItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;

/**
 * In-game test: founds a village through the real /village menu, places the starter villagers, builds houses,
 * runs dawn updates, and checks strikes, leaving, the bed guard, the menu tabs and the ledger.
 * Screenshots land in build\run\clientGameTest\screenshots.
 */
public class HeartholdClientGameTest implements FabricClientGameTest {
	/** Treasury: the first chest within DailyProcessor.TREASURY_SEARCH_RADIUS of the center. */
	private static final BlockPos CHEST = new BlockPos(1, 101, 0);
	/** Granary: a chest within FoodPlan.GRANARY_RADIUS of the center but outside the treasury search radius. */
	private static final BlockPos GRANARY = new BlockPos(-4, 101, 0);
	/** Closed, lit 5x5 house (outer x 4..8, z 4..8); bed head inside, foot one block north. */
	private static final BlockPos HOUSE_HEAD = new BlockPos(6, 101, 7);
	/** Same house without a roof (outer x -8..-4, z 4..8). */
	private static final BlockPos OPEN_HEAD = new BlockPos(-6, 101, 7);
	private static final BlockPos RESPAWN_HEAD = new BlockPos(10, 101, -6);
	private static final BlockPos RESERVED_HEAD = new BlockPos(14, 101, -6);
	/** Where the three starter villagers stand. The player at the center faces the middle one (the farmer). */
	private static final BlockPos[] SPOTS = {new BlockPos(-2, 101, -2), new BlockPos(0, 101, -2), new BlockPos(2, 101, -2)};
	private static final AABB AREA = new AABB(-30, 90, -30, 30, 120, 30);

	@Override
	public void runTest(ClientGameTestContext context) {
		expect(FabricLoader.getInstance().isModLoaded(Hearthold.MOD_ID), Hearthold.MOD_ID + " is not loaded");
		expect(FabricLoader.getInstance().isModLoaded("villagerpickup"), "villagerpickup is not loaded");
		context.waitForScreen(TitleScreen.class);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitTicks(60);
			new Run(context, world).execute();
		}
	}

	/** The whole scenario; state carried between steps lives in the fields. */
	private static final class Run {
		private final ClientGameTestContext context;
		private final TestSingleplayerContext world;
		/** Citizen ids of the villagers at SPOTS[0..2]: A (housed), B (farmer), C (leaves). */
		private final UUID[] citizens = new UUID[3];
		private String villageName;
		private long day0;

		Run(ClientGameTestContext context, TestSingleplayerContext world) {
			this.context = context;
			this.world = world;
		}

		void execute() {
			stage();
			foundViaMenu();
			attachmentSurvivesPickup();
			houseDetection();
			dawnUpdate();
			strikeAndLeaving();
			bedGuard();
			menuTabs();
			ledger();
			multiplayerAndDismiss();
		}

		// ---- setup ----

		private void stage() {
			cmd("gamemode survival @p");
			cmd("fill -12 100 -12 18 100 12 stone");
			cmd("fill -12 101 -12 18 110 12 air");
			cmd("kill @e[type=!minecraft:player]");
			cmd("tp @p 0.5 101 0.5 180 0");
			cmd("time set day");
			context.waitTicks(20);
		}

		// ---- 1. found the village through the menu ----

		private void foundViaMenu() {
			openVillageMenu();
			String title = context.computeOnClient(mc -> mc.gui.screen().getTitle().getString());
			expect(title.equals(VillageGui.NO_VILLAGE_TITLE), "no-village menu title: " + title);
			context.takeScreenshot("menu_no_village");
			click(VillageGui.FOUND_SLOT);
			context.waitTicks(10);

			String inv = server(server -> {
				ServerPlayer p = player(server);
				Optional<Village> ov = VillageData.get(server).byOwner(p.getUUID());
				if (ov.isEmpty()) return "no village after clicking Found";
				int villagers = 0;
				int ledgers = 0;
				int rods = 0;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack s = p.getInventory().getItem(i);
					if (s.is(ModItems.VILLAGER) && s.get(ModItems.STORED_VILLAGER) != null) villagers += s.getCount();
					if (LedgerBook.isLedger(s)) ledgers++;
					if (StewardRod.isRod(s)) rods++;
				}
				Village v = ov.get();
				return villagers + "|" + ledgers + "|" + rods + "|" + v.citizens.size() + "|" + v.center.toShortString();
			});
			expect(inv.equals("3|1|1|3|0, 101, 0"),
				"after Found: villagers|ledgers|rods|citizens|center expected 3|1|1|3|0, 101, 0 but got " + inv);
			villageName = server(server -> village(server).name);
			day0 = server(VillageService::day);
			String reopened = context.computeOnClient(mc -> mc.gui.screen() == null ? "none" : mc.gui.screen().getTitle().getString());
			expect(reopened.equals(villageName), "menu should reopen titled with the village name; title " + reopened);
			context.takeScreenshot("menu_after_found");
			closeScreen();
			// A second found must be refused.
			String again = server(server -> VillageService.found(player(server)).getString());
			expect(again.contains("already"), "second found should error, got: " + again);
			pass("1 found via menu (" + villageName + ", day " + day0 + ")");
		}

		// ---- 2. CitizenTag survives Villager Pickup ----

		private void attachmentSurvivesPickup() {
			String r = server(server -> {
				ServerLevel level = server.overworld();
				Village v = village(server);
				Villager placed = releaseFromInventory(server, SPOTS[0]);
				if (placed == null) return "release returned null";
				CitizenTag tag = CitizenTag.of(placed);
				if (tag == null) return "released starter villager has no CitizenTag";
				if (!tag.owner().equals(v.owner)) return "tag owner mismatch";
				Citizen c = v.citizens.get(tag.citizen());
				if (c == null) return "tag citizen " + tag.citizen() + " is not in the village";
				if (!c.seen) return "citizen not marked seen after placement";
				String name = placed.getCustomName() == null ? "-" : placed.getCustomName().getString();
				if (!name.equals(c.name)) return "villager name " + name + " != citizen " + c.name;

				// Capture again (as a sneak + right-click would) and put it back.
				ItemStack item = VillagerItem.capture(placed, level);
				placed.discard();
				Villager back = VillagerItem.release(item.get(ModItems.STORED_VILLAGER), level, SPOTS[0], 0);
				if (back == null) return "second release returned null";
				back.setNoAi(true);
				CitizenTag tag2 = CitizenTag.of(back);
				if (tag2 == null) return "CitizenTag lost after capture + release";
				if (!tag2.equals(tag)) return "CitizenTag changed: " + tag + " -> " + tag2;
				citizens[0] = tag.citizen();
				return "ok";
			});
			expect(r.equals("ok"), "2 attachment: " + r);
			pass("2 CitizenTag survives capture/release");
		}

		// ---- 3. house detection ----

		private void houseDetection() {
			server(server -> {
				ServerLevel level = server.overworld();
				buildHouse(level, 4, true);
				buildHouse(level, -8, false);
				level.setBlockAndUpdate(CHEST, Blocks.CHEST.defaultBlockState());
				level.setBlockAndUpdate(GRANARY, Blocks.CHEST.defaultBlockState());
				return null;
			});
			context.waitTicks(30); // light updates are asynchronous
			String r = server(server -> {
				ServerLevel level = server.overworld();
				RoomScanner.Result closed = WorldProbe.scanBed(level, HOUSE_HEAD);
				RoomScanner.Result open = WorldProbe.scanBed(level, OPEN_HEAD);
				if (!closed.ok() || closed.housing() != Housing.PRIVATE) return "closed house: " + closed;
				if (open.ok() || !open.problem().toLowerCase().contains("roof")) return "open-roof house: " + open;
				if (!level.getPoiManager().existsAtPosition(PoiTypes.HOME, HOUSE_HEAD)) return "no HOME poi at the house bed";
				return "ok";
			});
			expect(r.equals("ok"), "3 house detection: " + r);
			context.getInput().lookAt(30f, 15f);
			context.waitTicks(5);
			context.takeScreenshot("houses");
			pass("3 house detection (closed = private, open = no roof)");
		}

		/** 5x5x5 stone shell at x0..x0+4, z 4..8, y 100..104; door on the north wall, torch and bed inside. */
		private static void buildHouse(ServerLevel level, int x0, boolean roof) {
			for (int x = x0; x <= x0 + 4; x++) {
				for (int y = 100; y <= 104; y++) {
					for (int z = 4; z <= 8; z++) {
						boolean shell = x == x0 || x == x0 + 4 || y == 100 || y == 104 || z == 4 || z == 8;
						boolean hole = !roof && y == 104 && x > x0 && x < x0 + 4 && z > 4 && z < 8;
						level.setBlockAndUpdate(new BlockPos(x, y, z),
							shell && !hole ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
					}
				}
			}
			int mx = x0 + 2;
			BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
			level.setBlockAndUpdate(new BlockPos(mx, 101, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
			level.setBlockAndUpdate(new BlockPos(mx, 102, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
			level.setBlockAndUpdate(new BlockPos(x0 + 1, 101, 5), Blocks.TORCH.defaultBlockState());
			placeBed(level, new BlockPos(mx, 101, 7));
		}

		/** Red bed with its head at {@code head}, foot one block north. */
		private static void placeBed(ServerLevel level, BlockPos head) {
			BlockState foot = Blocks.BED.red().defaultBlockState()
				.setValue(AbstractBedBlock.FACING, Direction.SOUTH).setValue(AbstractBedBlock.PART, BedPart.FOOT);
			level.setBlockAndUpdate(head.north(), foot);
			level.setBlockAndUpdate(head, foot.setValue(AbstractBedBlock.PART, BedPart.HEAD));
		}

		// ---- 4. dawn update ----

		private void dawnUpdate() {
			String setup = server(server -> {
				ServerLevel level = server.overworld();
				Villager b = releaseFromInventory(server, SPOTS[1]);
				Villager c = releaseFromInventory(server, SPOTS[2]);
				if (b == null || c == null) return "could not place villagers 2 and 3";
				citizens[1] = CitizenTag.of(b).citizen();
				citizens[2] = CitizenTag.of(c).citizen();
				Villager a = villager(server, citizens[0]);
				a.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), HOUSE_HEAD));
				b.setVillagerData(b.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.FARMER));
				b.setVillagerXp(1); // keeps the profession without a job site
				Container granary = (Container) level.getBlockEntity(GRANARY);
				granary.setItem(0, new ItemStack(Items.BREAD, 20));
				village(server).taxRate = TaxRate.FAIR;
				return "ok";
			});
			expect(setup.equals("ok"), "4 setup: " + setup);
			context.getInput().lookAt(180f, 0f);
			context.waitTicks(10);
			context.takeScreenshot("villagers_placed");

			String r = server(server -> {
				Village v = village(server);
				DailyProcessor.processVillage(server, v, day0 + 1);
				Citizen a = v.citizens.get(citizens[0]);
				Citizen b = v.citizens.get(citizens[1]);
				Citizen c = v.citizens.get(citizens[2]);
				if (a == null || b == null || c == null) return "a citizen vanished on the first dawn";
				String housing = a.housing + "|" + b.housing + "|" + c.housing;
				if (!housing.equals("PRIVATE|NONE|NONE")) return "housing A|B|C = " + housing + " (A problem: " + a.homeProblem + ")";
				if (!b.profession.equals("Farmer")) return "B profession " + b.profession;
				int bread = count((Container) server.overworld().getBlockEntity(GRANARY), Items.BREAD);
				if (bread != 17) {
					return "granary bread after feeding 3: " + bread + " (expected 17); granary containers "
						+ DailyProcessor.granary(server.overworld(), v).size() + ", farmland " + v.farmland
						+ ", hungryDays " + a.hungryDays + "/" + b.hungryDays + "/" + c.hungryDays;
				}
				for (Citizen x : List.of(a, b, c)) {
					if (x.lastThoughts.isEmpty()) return x.name + " has no lastThoughts";
					if (x.hungryDays != 0) return x.name + " is hungry despite the granary";
				}
				if (v.chronicle.isEmpty()) return "chronicle empty";
				return "ok mood A=" + a.mood + " B=" + b.mood + " C=" + c.mood + " taxes=" + v.taxesTotal;
			});
			expect(r.startsWith("ok"), "4 first dawn: " + r);
			System.out.println("[hearthold-test] first dawn " + r);

			String t = server(server -> {
				Village v = village(server);
				v.citizens.get(citizens[1]).mood = 60;
				DailyProcessor.processVillage(server, v, day0 + 2);
				int emeralds = count((Container) server.overworld().getBlockEntity(CHEST), Items.EMERALD);
				if (v.taxesTotal <= 0) return "no taxes after a content farmer's dawn (B mood " + v.citizens.get(citizens[1]).mood + ")";
				if (emeralds <= 0 && v.pendingEmeralds <= 0) return "taxesTotal " + v.taxesTotal + " but no emeralds in the treasury or pending";
				return "ok taxesTotal=" + v.taxesTotal + " chest=" + emeralds + " pending=" + v.pendingEmeralds;
			});
			expect(t.startsWith("ok"), "4 taxes: " + t);
			pass("4 dawn update (" + t + ")");
		}

		// ---- 5. leaving and strikes ----

		private void strikeAndLeaving() {
			String r = server(server -> {
				Village v = village(server);
				Container granary = (Container) server.overworld().getBlockEntity(GRANARY);
				for (int i = 0; i < granary.getContainerSize(); i++) granary.setItem(i, ItemStack.EMPTY);
				Citizen c = v.citizens.get(citizens[2]);
				c.mood = 10;
				c.unhappyDays = DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS - 1;
				DailyProcessor.processVillage(server, v, day0 + 3);
				if (v.citizens.containsKey(citizens[2])) {
					Citizen still = v.citizens.get(citizens[2]);
					return "unhappy citizen did not leave: mood " + still.mood + " unhappyDays " + still.unhappyDays
						+ " thoughts " + still.lastThoughts;
				}
				if (villager(server, citizens[2]) != null) return "leaving citizen's entity is still in the world";
				if (v.citizens.size() != 2) return "citizens left: " + v.citizens.size();
				return "ok";
			});
			expect(r.equals("ok"), "5 leaving: " + r);
			pass("5a unhappy citizen left");

			// Control: the farmer (not on strike) trades normally.
			setStrike(false);
			regrabAndUse();
			boolean trades = context.computeOnClient(mc -> mc.gui.screen() instanceof MerchantScreen);
			expect(trades, "control: right-clicking the content farmer should open trading");
			context.takeScreenshot("trade_control");
			closeScreen();

			// On strike: the same click must not open trading.
			setStrike(true);
			regrabAndUse();
			boolean blockedClient = context.computeOnClient(mc -> !(mc.gui.screen() instanceof MerchantScreen));
			String blockedServer = server(server -> villager(server, citizens[1]).isTrading() + "|"
				+ (player(server).containerMenu instanceof MerchantMenu));
			context.takeScreenshot("strike_refused");
			if (!blockedClient) closeScreen();
			expect(blockedClient && blockedServer.equals("false|false"),
				"striking citizen opened trading (client blocked=" + blockedClient + ", server trading|menu=" + blockedServer + ")");

			// Back to work: trading works again, so the refused click above really reached the villager.
			setStrike(false);
			regrabAndUse();
			boolean tradesAgain = context.computeOnClient(mc -> mc.gui.screen() instanceof MerchantScreen);
			expect(tradesAgain, "after the strike ends, right-click should open trading again");
			closeScreen();
			pass("5b strike blocks trading");
		}

		private void setStrike(boolean strike) {
			server(server -> {
				village(server).citizens.get(citizens[1]).onStrike = strike;
				return null;
			});
		}

		/** Re-grabs the mouse with a tap on the floor, then right-clicks the farmer at SPOTS[1]. */
		private void regrabAndUse() {
			context.getInput().lookAt(new BlockPos(0, 100, 2));
			context.waitTicks(3);
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(5);
			context.getInput().lookAt(SPOTS[1]);
			context.waitTicks(3);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
		}

		// ---- 6. bed guard ----

		private void bedGuard() {
			server(server -> {
				ServerLevel level = server.overworld();
				placeBed(level, RESPAWN_HEAD);
				placeBed(level, RESERVED_HEAD);
				return null;
			});
			context.waitTicks(5);
			String r = server(server -> {
				ServerLevel level = server.overworld();
				PoiManager poi = level.getPoiManager();
				if (!poi.existsAtPosition(PoiTypes.HOME, RESPAWN_HEAD)) return "no HOME poi at the respawn bed";
				ServerPlayer p = player(server);
				p.setRespawnPosition(new ServerPlayer.RespawnConfig(
					LevelData.RespawnData.of(Level.OVERWORLD, RESPAWN_HEAD, 0, 0), false), false);
				Villager a = villager(server, citizens[0]);
				a.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(Level.OVERWORLD, RESPAWN_HEAD));
				BedGuard.tick(server);
				if (!BedGuard.isProtected(server, RESPAWN_HEAD)) return "respawn bed not protected";
				if (a.getBrain().getMemory(MemoryModuleType.HOME).isPresent()) return "villager still remembers the respawn bed as home";
				if (!VillageData.get(server).heldBeds.contains(RESPAWN_HEAD)) return "respawn bed not in heldBeds";
				if (freeTicket(poi, RESPAWN_HEAD)) return "respawn bed still has a free HOME ticket";

				Village v = village(server);
				v.reservedBeds.add(RESERVED_HEAD);
				BedGuard.tick(server);
				if (!BedGuard.isProtected(server, RESERVED_HEAD)) return "reserved bed not protected";
				if (!VillageData.get(server).heldBeds.contains(RESERVED_HEAD)) return "reserved bed not in heldBeds";
				if (freeTicket(poi, RESERVED_HEAD)) return "reserved bed still has a free HOME ticket";

				// Unreserving gives the ticket back.
				v.reservedBeds.remove(RESERVED_HEAD);
				BedGuard.tick(server);
				if (VillageData.get(server).heldBeds.contains(RESERVED_HEAD)) return "unreserved bed still held";
				if (!freeTicket(poi, RESERVED_HEAD)) return "unreserved bed has no free ticket";
				return "ok";
			});
			expect(r.equals("ok"), "6 bed guard: " + r);
			pass("6 bed guard (respawn + reserved beds)");
		}

		/** True if a villager could claim the bed now. Gives back any ticket taken by the probe. */
		private static boolean freeTicket(PoiManager poi, BlockPos head) {
			boolean free = poi.take(h -> h.is(PoiTypes.HOME), (h, p) -> p.equals(head), head, 1).isPresent();
			if (free) poi.release(head);
			return free;
		}

		// ---- 7. menu tabs ----

		private void menuTabs() {
			openVillageMenu();
			String title = context.computeOnClient(mc -> mc.gui.screen().getTitle().getString());
			expect(title.equals(villageName), "menu title " + title + " != village " + villageName);
			context.takeScreenshot("menu_overview");

			click(VillageGui.TAB_CITIZENS);
			int eggs = context.computeOnClient(mc -> {
				int n = 0;
				for (int i = VillageGui.CITIZEN_START; i < VillageGui.CITIZEN_START + VillageGui.PAGE_SIZE; i++) {
					if (mc.player.containerMenu.getSlot(i).getItem().is(Items.VILLAGER_SPAWN_EGG)) n++;
				}
				return n;
			});
			expect(eggs == 2, "citizens tab shows " + eggs + " citizens, expected 2");
			context.takeScreenshot("menu_citizens");

			click(VillageGui.TAB_STEWARD);
			TaxRate before = server(server -> village(server).taxRate);
			click(VillageGui.TAX_SLOT);
			TaxRate after = server(server -> village(server).taxRate);
			expect(after == before.next(), "tax button: " + before + " -> " + after);
			context.takeScreenshot("menu_steward");
			closeScreen();
			pass("7 menu tabs (tax " + before + " -> " + after + ")");
		}

		// ---- 8. ledger ----

		private void ledger() {
			String r = server(server -> {
				ServerPlayer p = player(server);
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack s = p.getInventory().getItem(i);
					if (!LedgerBook.isLedger(s)) continue;
					WrittenBookContent book = s.get(DataComponents.WRITTEN_BOOK_CONTENT);
					if (book == null) return "ledger has no WRITTEN_BOOK_CONTENT";
					StringBuilder all = new StringBuilder();
					for (Component page : book.getPages(false)) all.append(page.getString()).append('\n');
					String text = all.toString();
					if (!text.contains(villageName)) return "ledger lacks the village name; pages: " + text;
					if (!text.contains("Census")) return "ledger lacks 'Census'; pages: " + text;
					return "ok";
				}
				return "no ledger in the inventory";
			});
			expect(r.equals("ok"), "8 ledger: " + r);
			pass("8 ledger pages");
		}

		// ---- 9. dismiss by id, other players' villages and ledgers ----

		private void multiplayerAndDismiss() {
			String r = server(server -> {
				ServerPlayer p = player(server);
				Village v = village(server);
				// Two citizens with the same name: dismissing by id removes exactly the second one.
				Citizen first = new Citizen(UUID.randomUUID(), "Twin", 0);
				Citizen second = new Citizen(UUID.randomUUID(), "Twin", 0);
				v.citizens.put(first.id, first);
				v.citizens.put(second.id, second);
				Component reply = VillageService.dismiss(p, second.id);
				if (v.citizens.containsKey(second.id)) return "dismissed citizen still listed: " + reply.getString();
				if (!v.citizens.containsKey(first.id)) return "the other same-named citizen was dismissed";
				v.citizens.remove(first.id);

				// Another player's village: no center move into it, and its ledger is not rewritten by ours.
				UUID stranger = UUID.randomUUID();
				Village other = new Village(stranger, "Stranger", "Elsewhere", new BlockPos(300, 100, 300), 0);
				VillageData.get(server).villages.put(stranger, other);
				try {
					BlockPos before = v.center;
					VillageService.setCenter(p, new BlockPos(300, 100, 300));
					if (!v.center.equals(before)) return "center moved into another player's village";
					// Inventory.add moves the stack into a slot (the original is emptied), so track the slot.
					int slot = p.getInventory().getFreeSlot();
					if (slot < 0) return "no free slot for the foreign ledger";
					p.getInventory().setItem(slot, LedgerBook.create(server, other));
					LedgerBook.refresh(p, v);
					ItemStack foreign = p.getInventory().getItem(slot);
					WrittenBookContent book = foreign.get(DataComponents.WRITTEN_BOOK_CONTENT);
					if (book == null || !book.title().raw().equals("Elsewhere Ledger")) return "other village's ledger was rewritten";
					p.getInventory().setItem(slot, ItemStack.EMPTY);
				} finally {
					VillageData.get(server).villages.remove(stranger);
				}
				return "ok";
			});
			expect(r.equals("ok"), "9 multiplayer/dismiss: " + r);
			pass("9 dismiss by id, foreign village and ledger");
		}

		// ---- helpers ----

		private void openVillageMenu() {
			context.runOnClient(mc -> mc.player.connection.sendCommand("village"));
			context.waitForScreen(ContainerScreen.class);
			context.waitTicks(10);
			boolean chest = context.computeOnClient(mc -> mc.gui.screen() instanceof ContainerScreen cs
				&& cs.getMenu() instanceof ChestMenu m && m.getRowCount() == 6);
			expect(chest, "/village did not open a 9x6 chest menu");
		}

		/** Left-click a menu slot (the packet a real click sends). */
		private void click(int slot) {
			context.runOnClient(mc -> mc.gameMode.handleContainerInput(
				mc.player.containerMenu.containerId, slot, 0, ContainerInput.PICKUP, mc.player));
			context.waitTicks(10);
		}

		/** Closes the open menu like Escape does: the server is told, so it stops trading / closes the sgui. */
		private void closeScreen() {
			context.runOnClient(mc -> mc.player.closeContainer());
			context.waitTicks(10);
		}

		private void cmd(String command) {
			world.getServer().runCommand(command);
		}

		private <T> T server(Function<MinecraftServer, T> f) {
			return world.getServer().computeOnServer(f::apply);
		}

		private static ServerPlayer player(MinecraftServer server) {
			return server.getPlayerList().getPlayers().getFirst();
		}

		private static Village village(MinecraftServer server) {
			return VillageData.get(server).byOwner(player(server).getUUID()).orElseThrow();
		}

		/** The live villager carrying this citizen's tag, or null. */
		private static Villager villager(MinecraftServer server, UUID citizen) {
			List<Villager> list = server.overworld().getEntitiesOfClass(Villager.class, AREA, e -> e.isAlive()
				&& CitizenTag.of(e) != null && CitizenTag.of(e).citizen().equals(citizen));
			return list.isEmpty() ? null : list.getFirst();
		}

		/** Places the first villager item from the player's inventory at {@code pos} (NoAI) and uses it up. */
		private static Villager releaseFromInventory(MinecraftServer server, BlockPos pos) {
			ServerPlayer p = player(server);
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				ItemStack s = p.getInventory().getItem(i);
				StoredVillager stored = s.get(ModItems.STORED_VILLAGER);
				if (stored == null) continue;
				Villager v = VillagerItem.release(stored, server.overworld(), pos, 0);
				if (v == null) return null;
				v.setNoAi(true); // keep it where we put it and its memories untouched
				s.shrink(1);
				return v;
			}
			return null;
		}

		private static int count(Container c, Item item) {
			int n = 0;
			for (int i = 0; i < c.getContainerSize(); i++) {
				if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
			}
			return n;
		}

		private static void pass(String step) {
			System.out.println("[hearthold-test] PASS " + step);
		}
	}

	private static void expect(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
