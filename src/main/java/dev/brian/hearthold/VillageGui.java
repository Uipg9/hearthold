package dev.brian.hearthold;

import dev.brian.hearthold.core.DailyUpdate;
import dev.brian.hearthold.core.FoodPlan;
import dev.brian.hearthold.core.Mood;
import dev.brian.hearthold.core.TaxRate;
import dev.brian.hearthold.core.Tier;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * The /village chest menu (sgui, same style as Shopkeeper's /shop). Row 0 holds the tabs, rows 1-4 the
 * content, row 5 page/back buttons. Every redraw re-reads the village from {@link VillageData}.
 */
public final class VillageGui extends SimpleGui {
	public static final String NO_VILLAGE_TITLE = "Hearthold";

	public static final int TAB_OVERVIEW = 0;
	public static final int TAB_CITIZENS = 1;
	public static final int TAB_STEWARD = 2;
	public static final int CLOSE_SLOT = 8;

	/** No-village screen. */
	public static final int FOUND_SLOT = 22;

	// Overview tab
	public static final int TIER_SLOT = 19;
	public static final int MOOD_SLOT = 20;
	public static final int FOOD_SLOT = 21;
	public static final int TREASURY_SLOT = 22;
	public static final int CENTER_INFO_SLOT = 23;
	public static final int CHRONICLE_SLOT = 25;

	// Citizens tab
	public static final int CITIZEN_START = 9;
	public static final int PAGE_SIZE = 36;
	public static final int NO_CITIZENS_SLOT = 22;
	public static final int PREV_PAGE_SLOT = 45;
	public static final int NEXT_PAGE_SLOT = 53;

	// Citizen detail
	public static final int DETAIL_HEAD_SLOT = 13;
	public static final int[] THOUGHT_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
	public static final int BACK_SLOT = 49;
	public static final int DISMISS_SLOT = 51;

	// Steward tab
	public static final int LEDGER_SLOT = 19;
	public static final int ROD_SLOT = 20;
	public static final int TAX_SLOT = 21;
	public static final int MOVE_CENTER_SLOT = 22;
	public static final int ENROLL_SLOT = 23;
	public static final int IMMIGRANT_SLOT = 24;
	public static final int HELP_SLOT = 25;

	private static final int CHRONICLE_LINES = 8;
	private static final int WRAP = 42;
	private static final TextColor YELLOW_GREEN = TextColor.fromRgb(0x9ACD32);

	private int tab = TAB_OVERVIEW;
	private int page = 0;
	/** Citizen whose detail view is open, or null. */
	private UUID detail = null;
	/** Citizen whose Dismiss button was clicked once (next click confirms), or null. */
	private UUID dismissArmed = null;
	private final boolean hadVillage;

	private VillageGui(ServerPlayer player) {
		super(MenuType.GENERIC_9x6, player, false);
		setLockPlayerInventory(true); // sgui does not cancel player-inventory clicks otherwise
		Optional<Village> v = village();
		hadVillage = v.isPresent();
		setTitle(Component.literal(v.map(x -> x.name).orElse(NO_VILLAGE_TITLE)));
		refresh();
	}

	public static void open(ServerPlayer player) {
		new VillageGui(player).open();
	}

	private Optional<Village> village() {
		return VillageService.villageOf(player);
	}

	private MinecraftServer server() {
		return player.level().getServer();
	}

	// ---- rendering ----

	private void refresh() {
		Optional<Village> ov = village();
		if (ov.isPresent() != hadVillage && isOpen()) {
			// Founded (or lost) a village while open: reopen so the title matches.
			close();
			open(player);
			return;
		}
		for (int i = 0; i < getSize(); i++) clearSlot(i);
		if (ov.isEmpty()) {
			drawNoVillage();
			return;
		}
		Village v = ov.get();
		drawTabs();
		if (detail != null && !v.citizens.containsKey(detail)) detail = null;
		switch (tab) {
			case TAB_CITIZENS -> {
				if (detail != null) drawDetail(v.citizens.get(detail));
				else drawCitizens(v);
			}
			case TAB_STEWARD -> drawSteward(v);
			default -> drawOverview(v);
		}
	}

	private void fillRow(int row) {
		for (int i = row * 9; i < row * 9 + 9; i++) {
			if (getGuiElement(i) == null) setSlot(i, new GuiElementBuilder(Items.STAINED_GLASS_PANE.gray()).setName(Component.empty()));
		}
	}

	private void drawNoVillage() {
		GuiElementBuilder bell = new GuiElementBuilder(Items.BELL).setName(plain("Found Village Here", ChatFormatting.GOLD))
			.glow()
			.setLore(lines(ChatFormatting.GRAY,
				"Start a village where you stand.",
				"",
				"You get:",
				" - " + VillageService.STARTER_VILLAGERS + " villagers (as items)",
				" - the Steward's Ledger (a book)",
				" - the Steward's Rod",
				"",
				"The village center is your current position.",
				"One village per player, Overworld only."))
			.setCallback((i, t, a, g) -> act(() -> VillageService.found(player)));
		bell.addLoreLine(plain("Click to found", ChatFormatting.GREEN));
		setSlot(FOUND_SLOT, bell);
		setSlot(CLOSE_SLOT, closeButton());
		fillRow(0);
		fillRow(5);
	}

	private void drawTabs() {
		setSlot(TAB_OVERVIEW, tabButton(Items.BELL, "Overview", TAB_OVERVIEW, "Tier, mood, food, treasury, chronicle"));
		setSlot(TAB_CITIZENS, tabButton(Items.VILLAGER_SPAWN_EGG, "Citizens", TAB_CITIZENS, "Every villager's mood and needs"));
		setSlot(TAB_STEWARD, tabButton(Items.WRITABLE_BOOK, "Steward", TAB_STEWARD, "Taxes, tools and actions"));
		setSlot(CLOSE_SLOT, closeButton());
		fillRow(0);
	}

	private GuiElementBuilder tabButton(Item icon, String name, int index, String desc) {
		GuiElementBuilder b = new GuiElementBuilder(icon)
			.setName(plain(name, tab == index ? ChatFormatting.GOLD : ChatFormatting.YELLOW))
			.addLoreLine(plain(desc, ChatFormatting.GRAY))
			.setCallback((i, t, a, g) -> {
				tab = index;
				page = 0;
				detail = null;
				dismissArmed = null;
				click();
				refresh();
			});
		if (tab == index) b.glow();
		return b;
	}

	private GuiElementBuilder closeButton() {
		return new GuiElementBuilder(Items.BARRIER).setName(plain("Close", ChatFormatting.RED))
			.setCallback((i, t, a, g) -> {
				click();
				close();
			});
	}

	private void drawOverview(Village v) {
		int n = v.citizens.size();
		Tier tier = v.tier();
		Tier next = tier.next();
		setSlot(TIER_SLOT, new GuiElementBuilder(Items.LECTERN).setName(plain(tier.label(), ChatFormatting.GOLD))
			.addLoreLine(plain("Citizens: " + n, ChatFormatting.WHITE))
			.addLoreLine(plain(next == null ? "Top tier reached"
				: "Next tier (" + next.label() + ") at " + next.minCitizens() + " citizens", ChatFormatting.GRAY))
			.addLoreLine(plain("A new tier brings a free immigrant.", ChatFormatting.DARK_GRAY)));

		int sum = 0;
		int striking = 0;
		int hungry = 0;
		for (Citizen c : v.citizens.values()) {
			sum += c.mood;
			if (c.onStrike) striking++;
			if (c.hungryDays > 0) hungry++;
		}
		GuiElementBuilder mood = new GuiElementBuilder(Items.CAKE).setName(plain("Mood", ChatFormatting.GOLD));
		if (n == 0) {
			mood.addLoreLine(plain("Nobody lives here yet.", ChatFormatting.GRAY));
		} else {
			int avg = Math.round((float) sum / n);
			Mood.Band band = Mood.band(avg);
			mood.addLoreLine(colored("Average " + avg + " - " + band.label(), bandColor(band)));
			mood.addLoreLine(plain("On strike: " + striking, striking > 0 ? ChatFormatting.RED : ChatFormatting.GRAY));
		}
		for (Component c : lines(ChatFormatting.DARK_GRAY, "Unhappy villagers strike (no trades, no taxes) and leave after "
			+ DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS + " unhappy days.")) mood.addLoreLine(c);
		setSlot(MOOD_SLOT, mood);

		int need = FoodPlan.farmlandNeeded(n);
		GuiElementBuilder food = new GuiElementBuilder(Items.WHEAT).setName(plain("Food", ChatFormatting.GOLD))
			.addLoreLine(plain("Planted farmland: " + v.farmland + " / " + need,
				v.farmland >= need ? ChatFormatting.GREEN : ChatFormatting.YELLOW))
			.addLoreLine(plain("Hungry villagers: " + hungry, hungry > 0 ? ChatFormatting.RED : ChatFormatting.GRAY));
		for (Component c : lines(ChatFormatting.DARK_GRAY, "Each villager eats one meal a day. "
			+ FoodPlan.FARMLAND_PER_VILLAGER + " planted farmland feed one villager; the rest eat from the granary: "
			+ "food in chests or barrels within " + FoodPlan.GRANARY_RADIUS + " blocks of the center.")) food.addLoreLine(c);
		setSlot(FOOD_SLOT, food);

		String where = v.treasury != null ? "chest at " + v.treasury.toShortString() : "a chest next to the center";
		GuiElementBuilder treasury = new GuiElementBuilder(Items.CHEST).setName(plain("Treasury", ChatFormatting.GOLD))
			.addLoreLine(plain("Where: " + where, ChatFormatting.WHITE))
			.addLoreLine(plain("Tax rate: " + v.taxRate.label(), ChatFormatting.WHITE))
			.addLoreLine(plain("Income at last dawn: " + v.incomeYesterday + " emeralds", ChatFormatting.GREEN))
			.addLoreLine(plain("Total taxes: " + v.taxesTotal + " emeralds", ChatFormatting.GRAY))
			.addLoreLine(plain("Pending (treasury full/missing): " + v.pendingEmeralds,
				v.pendingEmeralds > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY))
			.addLoreLine(plain("Content villagers pay taxes each dawn.", ChatFormatting.DARK_GRAY));
		setSlot(TREASURY_SLOT, treasury);

		setSlot(CENTER_INFO_SLOT, new GuiElementBuilder(Items.MAP).setName(plain("Village center", ChatFormatting.GOLD))
			.addLoreLine(plain(v.center.toShortString(), ChatFormatting.WHITE))
			.addLoreLine(plain("Citizens live within " + Village.RADIUS + " blocks of it.", ChatFormatting.GRAY))
			.addLoreLine(plain("Founded on day " + v.foundedDay + " by " + v.ownerName, ChatFormatting.DARK_GRAY)));

		GuiElementBuilder chron = new GuiElementBuilder(Items.BOOK).setName(plain("Chronicle", ChatFormatting.GOLD));
		List<String> ch = v.chronicle;
		if (ch.isEmpty()) chron.addLoreLine(plain("Nothing has happened yet.", ChatFormatting.GRAY));
		for (int i = Math.max(0, ch.size() - CHRONICLE_LINES); i < ch.size(); i++) {
			for (Component c : lines(ChatFormatting.GRAY, ch.get(i))) chron.addLoreLine(c);
		}
		setSlot(CHRONICLE_SLOT, chron);
		fillRow(5);
	}

	private void drawCitizens(Village v) {
		List<Citizen> all = new ArrayList<>(v.citizens.values());
		int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		page = Math.max(0, Math.min(page, pages - 1));
		if (all.isEmpty()) {
			setSlot(NO_CITIZENS_SLOT, new GuiElementBuilder(Items.PAPER).setName(plain("No citizens yet", ChatFormatting.GRAY))
				.addLoreLine(plain("Place your villager items, or enroll", ChatFormatting.DARK_GRAY))
				.addLoreLine(plain("nearby villagers from the Steward tab.", ChatFormatting.DARK_GRAY)));
		}
		int from = page * PAGE_SIZE;
		for (int i = 0; i < PAGE_SIZE && from + i < all.size(); i++) {
			Citizen c = all.get(from + i);
			UUID id = c.id;
			setSlot(CITIZEN_START + i, citizenIcon(c)
				.addLoreLine(plain("Click for thoughts", ChatFormatting.AQUA))
				.setCallback((s, t, a, g) -> {
					detail = id;
					dismissArmed = null;
					click();
					refresh();
				}));
		}
		if (page > 0) setSlot(PREV_PAGE_SLOT, pageButton("Previous page", pages, -1));
		if (page < pages - 1) setSlot(NEXT_PAGE_SLOT, pageButton("Next page", pages, 1));
		fillRow(5);
	}

	private GuiElementBuilder pageButton(String name, int pages, int delta) {
		return new GuiElementBuilder(Items.ARROW).setName(plain(name, ChatFormatting.AQUA))
			.addLoreLine(plain("Page " + (page + 1) + " of " + pages, ChatFormatting.GRAY))
			.setCallback((i, t, a, g) -> {
				page += delta;
				click();
				refresh();
			});
	}

	private static GuiElementBuilder citizenIcon(Citizen c) {
		Mood.Band band = c.band();
		GuiElementBuilder b = new GuiElementBuilder(Items.VILLAGER_SPAWN_EGG)
			.setName(plain(c.name + " - " + c.profession, ChatFormatting.WHITE))
			.addLoreLine(colored("Mood " + c.mood + " - " + band.label(), bandColor(band)));
		if (c.onStrike) {
			b.addLoreLine(plain("ON STRIKE (" + c.unhappyDays + "/" + DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS
				+ " days unhappy)", ChatFormatting.RED));
		}
		if (!c.seen) b.addLoreLine(plain("Not placed yet", ChatFormatting.YELLOW));
		boolean housed = c.housing.housed();
		b.addLoreLine(need(housed, "Home: " + c.housing.label()));
		if (!housed && !c.homeProblem.isEmpty()) b.addLoreLine(plain("   " + c.homeProblem, ChatFormatting.DARK_GRAY));
		b.addLoreLine(need(c.hungryDays == 0, c.hungryDays == 0 ? "Food: fed" : "Food: hungry " + c.hungryDays + " day(s)"));
		if (c.child || c.profession.equals("Child")) {
			b.addLoreLine(plain("- Job: none needed (child)", ChatFormatting.GRAY));
		} else {
			// Same rule as the ledger census: anything but "Unemployed" counts as a job.
			boolean job = !c.profession.equals("Unemployed");
			b.addLoreLine(need(job, job ? "Job: " + c.profession : "Job: none"));
		}
		return b;
	}

	private static Component need(boolean ok, String text) {
		return plain((ok ? "✔ " : "✖ ") + text, ok ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private void drawDetail(Citizen c) {
		setSlot(DETAIL_HEAD_SLOT, citizenIcon(c)
			.addLoreLine(plain("Taxes paid: " + c.taxesPaid + " emeralds", ChatFormatting.GRAY))
			.addLoreLine(plain("Joined on day " + c.joinedDay, ChatFormatting.GRAY))
			.glow());
		List<String> thoughts = c.lastThoughts;
		if (thoughts.isEmpty()) {
			setSlot(THOUGHT_SLOTS[0], new GuiElementBuilder(Items.PAPER).setName(plain("No thoughts yet", ChatFormatting.GRAY))
				.addLoreLine(plain("Thoughts are tallied at dawn.", ChatFormatting.DARK_GRAY)));
		}
		for (int i = 0; i < thoughts.size() && i < THOUGHT_SLOTS.length; i++) {
			String t = thoughts.get(i);
			boolean bad = t.startsWith("-");
			ChatFormatting color = t.startsWith("+") ? ChatFormatting.GREEN : bad ? ChatFormatting.RED : ChatFormatting.GRAY;
			setSlot(THOUGHT_SLOTS[i], new GuiElementBuilder(bad ? Items.PAPER : Items.BOOK).setName(plain(t, color)));
		}
		setSlot(BACK_SLOT, new GuiElementBuilder(Items.ARROW).setName(plain("Back", ChatFormatting.AQUA))
			.setCallback((i, ty, a, g) -> {
				detail = null;
				dismissArmed = null;
				click();
				refresh();
			}));
		UUID id = c.id;
		String name = c.name;
		boolean armed = id.equals(dismissArmed);
		GuiElementBuilder dismiss = new GuiElementBuilder(Items.BARRIER)
			.setName(plain(armed ? "Click again to confirm" : "Dismiss citizen", ChatFormatting.RED))
			.setLore(lines(ChatFormatting.GRAY, "Removes them from the census. Use for villagers that were lost."))
			.setCallback((i, ty, a, g) -> {
				if (!id.equals(dismissArmed)) {
					dismissArmed = id;
					click();
					refresh();
					return;
				}
				dismissArmed = null;
				act(() -> {
					Component reply = VillageService.dismiss(player, name);
					if (!isError(reply)) detail = null; // back to the citizens list
					return reply;
				});
			});
		if (armed) dismiss.glow();
		setSlot(DISMISS_SLOT, dismiss);
		fillRow(5);
	}

	private void drawSteward(Village v) {
		setSlot(LEDGER_SLOT, new GuiElementBuilder(Items.WRITTEN_BOOK).setName(plain("Get a new Ledger", ChatFormatting.GOLD))
			.setLore(lines(ChatFormatting.GRAY, "A fresh Steward's Ledger with the census, rules and chronicle."
				+ " Ledgers you carry update at dawn."))
			.setCallback((i, t, a, g) -> act(VillageGui.this::giveLedger)));

		setSlot(ROD_SLOT, new GuiElementBuilder(Items.STICK).setName(plain("Get a Steward's Rod", ChatFormatting.GOLD)).glow()
			.setLore(lines(ChatFormatting.GRAY,
				"Right-click a chest or barrel: treasury.",
				"Right-click a bed: reserve it for you.",
				"Right-click a bell: move the center."))
			.setCallback((i, t, a, g) -> act(VillageGui.this::giveRod)));

		TaxRate rate = v.taxRate;
		Item taxIcon = switch (rate) {
			case LOW -> Items.GOLD_NUGGET;
			case FAIR -> Items.EMERALD;
			case HIGH -> Items.EMERALD_BLOCK;
		};
		setSlot(TAX_SLOT, new GuiElementBuilder(taxIcon).setName(plain("Tax rate: " + rate.label(), ChatFormatting.GOLD))
			.addLoreLine(rateLine(TaxRate.LOW, rate, "x0.5 taxes, +6 mood"))
			.addLoreLine(rateLine(TaxRate.FAIR, rate, "x1 taxes, 0 mood"))
			.addLoreLine(rateLine(TaxRate.HIGH, rate, "x1.75 taxes, -10 mood"))
			.addLoreLine(plain("Click to change", ChatFormatting.AQUA))
			.setCallback((i, t, a, g) -> act(VillageGui.this::cycleTax)));

		List<Component> centerLore = new ArrayList<>();
		centerLore.add(plain("Now: " + v.center.toShortString(), ChatFormatting.WHITE));
		centerLore.addAll(lines(ChatFormatting.GRAY, "Sets the village center to where you stand. Citizens live within "
			+ Village.RADIUS + " blocks of it; the granary and default treasury are next to it."));
		setSlot(MOVE_CENTER_SLOT, new GuiElementBuilder(Items.COMPASS).setName(plain("Move center here", ChatFormatting.GOLD))
			.setLore(centerLore)
			.setCallback((i, t, a, g) -> act(() -> VillageService.setCenter(player, player.blockPosition()))));

		setSlot(ENROLL_SLOT, new GuiElementBuilder(Items.LEAD).setName(plain("Enroll nearby villagers", ChatFormatting.GOLD))
			.setLore(lines(ChatFormatting.GRAY, "Every villager within " + Village.RADIUS
				+ " blocks of the center that is not a citizen yet joins your village."))
			.setCallback((i, t, a, g) -> act(() -> enroll(player))));

		setSlot(IMMIGRANT_SLOT, new GuiElementBuilder(Items.EMERALD, VillageService.IMMIGRANT_COST)
			.setName(plain("Buy an immigrant - " + VillageService.IMMIGRANT_COST + " emeralds", ChatFormatting.GOLD))
			.setLore(lines(ChatFormatting.GRAY, "Pay " + VillageService.IMMIGRANT_COST
				+ " emeralds from your inventory for a new villager item. Place them and give them a home."))
			.setCallback((i, t, a, g) -> act(() -> VillageService.buyImmigrant(player))));

		setSlot(HELP_SLOT, new GuiElementBuilder(Items.KNOWLEDGE_BOOK).setName(plain("How it works", ChatFormatting.AQUA))
			.setLore(lines(ChatFormatting.GRAY,
				"Home: a bed in a room with walls, a roof, a door and light.",
				"Food: " + FoodPlan.FARMLAND_PER_VILLAGER + " planted farmland per villager, or food in chests/barrels"
					+ " within " + FoodPlan.GRANARY_RADIUS + " blocks of the center.",
				"Job: a workstation near a jobless villager.",
				"Rod: right-click a chest (treasury), a bed (reserve it) or a bell (center).",
				"Happy villagers pay more taxes each dawn. Unhappy ones strike (no trades, no taxes) and leave after "
					+ DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS + " unhappy days.")));
		fillRow(5);
	}

	private static Component rateLine(TaxRate r, TaxRate current, String effect) {
		return plain((r == current ? "> " : "  ") + r.label() + ": " + effect,
			r == current ? ChatFormatting.YELLOW : ChatFormatting.GRAY);
	}

	// ---- actions (shared with /village) ----

	static Component giveLedger(ServerPlayer p) {
		Optional<Village> ov = VillageService.villageOf(p);
		if (ov.isEmpty()) return VillageService.error("Found a village first.");
		VillageService.giveOrDrop(p, LedgerBook.create(p.level().getServer(), ov.get()));
		return VillageService.info("Here is a new Steward's Ledger.");
	}

	static Component giveRod(ServerPlayer p) {
		if (VillageService.villageOf(p).isEmpty()) return VillageService.error("Found a village first.");
		VillageService.giveOrDrop(p, StewardRod.create());
		return VillageService.info("Here is a Steward's Rod.");
	}

	static Component setTax(ServerPlayer p, TaxRate rate) {
		Optional<Village> ov = VillageService.villageOf(p);
		if (ov.isEmpty()) return VillageService.error("Found a village first.");
		Village v = ov.get();
		v.taxRate = rate;
		VillageService.data(p.level().getServer()).setDirty();
		LedgerBook.refresh(p, v);
		return VillageService.info("Tax rate set to " + rate.label() + ".");
	}

	static Component enroll(ServerPlayer p) {
		Optional<Village> ov = VillageService.villageOf(p);
		if (ov.isEmpty()) return VillageService.error("Found a village first.");
		int n = VillageService.enrollNearby(p);
		if (n == 0) return VillageService.error("No new villagers within " + Village.RADIUS + " blocks of the center.");
		return VillageService.info(n + (n == 1 ? " villager joined " : " villagers joined ") + ov.get().name + ".");
	}

	/** One or two chat lines for /village info. */
	static Component summary(ServerPlayer p) {
		Optional<Village> ov = VillageService.villageOf(p);
		if (ov.isEmpty()) return VillageService.error("You have no village. Use /village found where you want it.");
		Village v = ov.get();
		int n = v.citizens.size();
		int sum = 0;
		int striking = 0;
		for (Citizen c : v.citizens.values()) {
			sum += c.mood;
			if (c.onStrike) striking++;
		}
		String mood = n == 0 ? "no citizens yet" : "mood " + Math.round((float) sum / n) + " avg, " + striking + " on strike";
		return VillageService.info(v.name + " (" + v.tier().label() + "): " + n + " citizens, " + mood
			+ ". Tax " + v.taxRate.label() + ", " + v.incomeYesterday + " emeralds at last dawn, " + v.taxesTotal
			+ " total. Farmland " + v.farmland + "/" + FoodPlan.farmlandNeeded(n) + ". Center " + v.center.toShortString() + ".");
	}

	private Component giveLedger() {
		return giveLedger(player);
	}

	private Component giveRod() {
		return giveRod(player);
	}

	private Component cycleTax() {
		Optional<Village> ov = village();
		return ov.isEmpty() ? VillageService.error("Found a village first.") : setTax(player, ov.get().taxRate.next());
	}

	/** Runs an action, replies in chat, plays a sound by outcome and redraws. */
	private void act(Supplier<Component> action) {
		Component reply;
		try {
			reply = action.get();
		} catch (RuntimeException ex) {
			Hearthold.LOGGER.error("Village menu action failed", ex);
			reply = VillageService.error("Something went wrong.");
		}
		player.sendSystemMessage(reply);
		if (isError(reply)) fail();
		else ok();
		refresh();
	}

	/** VillageService.error() colors its message part red. */
	static boolean isError(Component reply) {
		TextColor red = TextColor.fromLegacyFormat(ChatFormatting.RED);
		for (Component sib : reply.getSiblings()) {
			if (red.equals(sib.getStyle().getColor())) return true;
		}
		return false;
	}

	// ---- helpers ----

	private static Component plain(String s, ChatFormatting color) {
		return Component.literal(s).withStyle(Style.EMPTY.withItalic(false).withColor(color));
	}

	private static Component colored(String s, TextColor color) {
		return Component.literal(s).withStyle(Style.EMPTY.withItalic(false).withColor(color));
	}

	static TextColor bandColor(Mood.Band band) {
		return switch (band) {
			case HAPPY -> TextColor.fromLegacyFormat(ChatFormatting.GREEN);
			case CONTENT -> YELLOW_GREEN;
			case STRESSED -> TextColor.fromLegacyFormat(ChatFormatting.GOLD);
			case UNHAPPY -> TextColor.fromLegacyFormat(ChatFormatting.RED);
		};
	}

	/** Word-wraps each paragraph into lore lines. */
	private static List<Component> lines(ChatFormatting color, String... paragraphs) {
		List<Component> out = new ArrayList<>();
		for (String p : paragraphs) {
			if (p.isEmpty()) {
				out.add(plain("", color));
				continue;
			}
			StringBuilder line = new StringBuilder();
			for (String word : p.split(" ")) {
				if (line.length() > 0 && line.length() + 1 + word.length() > WRAP) {
					out.add(plain(line.toString(), color));
					line.setLength(0);
				}
				if (line.length() > 0) line.append(' ');
				line.append(word);
			}
			if (line.length() > 0) out.add(plain(line.toString(), color));
		}
		return out;
	}

	private void click() {
		play(SoundEvents.UI_BUTTON_CLICK.value());
	}

	private void ok() {
		play(SoundEvents.EXPERIENCE_ORB_PICKUP);
	}

	private void fail() {
		play(SoundEvents.NOTE_BLOCK_BASS.value());
	}

	private void play(SoundEvent sound) {
		player.playSound(sound, 0.8f, 1.0f);
	}
}
