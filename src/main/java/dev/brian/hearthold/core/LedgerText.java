package dev.brian.hearthold.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Text of the Steward's Ledger (a vanilla written book). Guide pages unlock as the village
 * progresses; the census and chronicle are rewritten every dawn.
 */
public final class LedgerText {
	private LedgerText() {}

	public static final int CHARS_PER_LINE = 19;
	public static final int LINES_PER_PAGE = 13;
	/** Put in a line list to force a new page. */
	public static final String BREAK = "\u0000BREAK";
	/** Chronicle lines shown in the book (newest last). */
	public static final int CHRONICLE_LINES = 24;

	public record CitizenLine(String name, String profession, int mood, Mood.Band band, boolean housed, boolean fed,
			boolean working, boolean striking) {
	}

	/**
	 * @param farmland       planted farmland counted at the last dawn
	 * @param taxesTotal     emeralds paid since founding
	 * @param incomeYesterday emeralds paid at the last dawn
	 */
	public record Info(String villageName, String owner, long day, Tier tier, TaxRate taxRate, int citizens,
			int farmland, long taxesTotal, int incomeYesterday, String treasuryWhere, List<CitizenLine> census,
			List<String> chronicle, boolean jobsUnlocked, boolean taxesUnlocked) {
	}

	public static int visualLines(String page) {
		int n = 0;
		for (String line : page.split("\n", -1)) {
			n += Math.max(1, (line.length() + CHARS_PER_LINE - 1) / CHARS_PER_LINE);
		}
		return n;
	}

	public static List<String> paginate(List<String> lines) {
		List<String> pages = new ArrayList<>();
		List<String> cur = new ArrayList<>();
		int used = 0;
		for (String line : lines) {
			if (BREAK.equals(line)) {
				if (!cur.isEmpty()) pages.add(String.join("\n", cur));
				cur = new ArrayList<>();
				used = 0;
				continue;
			}
			int h = visualLines(line);
			if (used + h > LINES_PER_PAGE && !cur.isEmpty()) {
				pages.add(String.join("\n", cur));
				cur = new ArrayList<>();
				used = 0;
			}
			cur.add(line);
			used += h;
		}
		if (!cur.isEmpty()) pages.add(String.join("\n", cur));
		return pages;
	}

	private static String yes(boolean b) {
		return b ? "✔" : "✖";
	}

	public static List<String> pages(Info i) {
		List<String> l = new ArrayList<>();
		// Title
		l.add("  Steward's Ledger");
		l.add("");
		l.add(i.villageName());
		l.add("Kept by " + i.owner());
		l.add("");
		l.add("Day " + i.day() + " - " + i.tier().label());
		l.add("Citizens: " + i.citizens());
		Tier next = i.tier().next();
		l.add(next == null ? "Top tier reached!" : "Next: " + next.label() + " at " + next.minCitizens());
		l.add("");
		l.add("Open the menu with /village");
		l.add(BREAK);
		// Houses
		l.add("Building a House");
		l.add("");
		l.add("Every villager needs a bed in a real room:");
		l.add("- walls and a roof");
		l.add("- a door");
		l.add("- light (a torch)");
		l.add("");
		l.add("1 bed per room: +8");
		l.add("2 beds: -2");
		l.add("3+ beds: -6");
		l.add(BREAK);
		// Food
		int need = FoodPlan.farmlandNeeded(i.citizens());
		l.add("Feeding the Village");
		l.add("");
		l.add("Each villager eats one meal a day.");
		l.add(FoodPlan.FARMLAND_PER_VILLAGER + " planted farmland feed 1 villager.");
		l.add("Farmland: " + i.farmland() + " / " + need);
		l.add("");
		l.add("Extra meals come from the granary: food in chests or barrels within "
			+ FoodPlan.GRANARY_RADIUS + " blocks of the center.");
		l.add(BREAK);
		// Mood
		l.add("Mood");
		l.add("");
		l.add("Happy 70+: pays x1.5");
		l.add("Content 50+: pays x1");
		l.add("Stressed 35+: x0.5");
		l.add("Unhappy: on strike, no trades or taxes.");
		l.add("Unhappy " + DailyUpdate.LEAVE_AFTER_UNHAPPY_DAYS + " days: they leave.");
		l.add(BREAK);
		if (i.jobsUnlocked()) {
			l.add("Jobs & Work");
			l.add("");
			l.add("Place a workstation near a jobless villager (composter, lectern, blast furnace...).");
			l.add("Workers pay taxes; the jobless get sad.");
			l.add("Nitwits and children are exempt.");
			l.add(BREAK);
		}
		if (i.taxesUnlocked()) {
			l.add("Taxes & Tribute");
			l.add("");
			l.add("Rate: " + i.taxRate().label());
			l.add("Treasury: " + i.treasuryWhere());
			l.add("Last dawn: " + i.incomeYesterday() + " emeralds");
			l.add("Total: " + i.taxesTotal());
			l.add("");
			l.add("Low: +6 mood, High: -10 mood.");
			l.add(BREAK);
		}
		// Census
		l.add("Census");
		l.add("");
		if (i.census().isEmpty()) l.add("Nobody lives here yet. Place your villagers!");
		for (CitizenLine c : i.census()) {
			l.add(c.name() + " (" + c.profession() + ")");
			l.add(" Mood " + c.mood() + " " + c.band().label() + (c.striking() ? " STRIKE" : ""));
			l.add(" Home" + yes(c.housed()) + " Food" + yes(c.fed()) + " Job" + yes(c.working()));
		}
		l.add(BREAK);
		// Chronicle
		l.add("Chronicle");
		l.add("");
		List<String> ch = i.chronicle();
		int from = Math.max(0, ch.size() - CHRONICLE_LINES);
		for (String s : ch.subList(from, ch.size())) l.add(s);
		return paginate(l);
	}
}
