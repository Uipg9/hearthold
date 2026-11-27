package dev.brian.hearthold.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LedgerTextTest {
	@Test
	void paginateKeepsPagesShort() {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < 30; i++) lines.add("line " + i);
		List<String> pages = LedgerText.paginate(lines);
		assertTrue(pages.size() >= 3);
		for (String p : pages) assertTrue(LedgerText.visualLines(p) <= LedgerText.LINES_PER_PAGE, p);
		assertTrue(pages.get(0).startsWith("line 0"));
	}

	@Test
	void longLinesCountAsSeveral() {
		assertEquals(1, LedgerText.visualLines("short"));
		assertEquals(2, LedgerText.visualLines("x".repeat(LedgerText.CHARS_PER_LINE + 1)));
	}

	@Test
	void pageBreakMarkerForcesNewPage() {
		List<String> pages = LedgerText.paginate(List.of("a", LedgerText.BREAK, "b"));
		assertEquals(List.of("a", "b"), pages);
	}

	@Test
	void freshVillageBookHasGuidePages() {
		LedgerText.Info info = new LedgerText.Info("Oakmere", "Brian", 3, Tier.HAMLET, TaxRate.FAIR, 3, 0, 0, 0,
			"none yet", List.of(), List.of("Day 3: Oakmere was founded."), false, false);
		String all = String.join("\n", LedgerText.pages(info));
		assertTrue(all.contains("Oakmere"));
		assertTrue(all.toLowerCase().contains("door"));
		assertTrue(all.toLowerCase().contains("farmland"));
		assertFalse(all.contains("Taxes & Tribute"), "tax page stays locked until the first tax is paid");
		assertFalse(all.contains("Jobs & Work"), "jobs page stays locked until a villager is placed");
		assertTrue(all.contains("Day 3: Oakmere was founded."));
	}

	@Test
	void unlockedPagesAndCensusAppear() {
		LedgerText.CitizenLine c = new LedgerText.CitizenLine("Alda", "Farmer", 62, Mood.Band.CONTENT, true, true, true, false);
		LedgerText.Info info = new LedgerText.Info("Oakmere", "Brian", 9, Tier.HAMLET, TaxRate.HIGH, 3, 4, 20, 7,
			"chest at 1, 64, 2", List.of(c), List.of(), true, true);
		String all = String.join("\n", LedgerText.pages(info));
		assertTrue(all.contains("Taxes & Tribute"));
		assertTrue(all.contains("Jobs & Work"));
		assertTrue(all.contains("Alda"));
		assertTrue(all.contains("62"));
	}
}
