package dev.brian.hearthold;

import dev.brian.hearthold.core.LedgerText;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;

/** The Steward's Ledger: a vanilla written book tagged in CUSTOM_DATA (no new item). */
public final class LedgerBook {
	private LedgerBook() {}

	static final String KEY = "hearthold_ledger";

	public static ItemStack create(MinecraftServer server, Village v) {
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		CompoundTag t = new CompoundTag();
		t.putString("owner", v.owner.toString());
		CustomData.update(DataComponents.CUSTOM_DATA, book, root -> root.put(KEY, t));
		write(server, book, v);
		return book;
	}

	public static boolean isLedger(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.WRITTEN_BOOK)) return false;
		CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
		return cd != null && cd.copyTag().getCompound(KEY).isPresent();
	}

	/** True if this CUSTOM_DATA root is a ledger written for {@code owner}'s village. */
	static boolean isOwnedBy(CompoundTag customData, UUID owner) {
		return customData.getCompound(KEY).flatMap(t -> t.getString("owner"))
			.map(owner.toString()::equals).orElse(false);
	}

	/** Rewrites every ledger of this village in the player's inventory (other villages' ledgers stay as they are). */
	public static int refresh(ServerPlayer p, Village v) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			CustomData cd = s.get(DataComponents.CUSTOM_DATA);
			if (isLedger(s) && isOwnedBy(cd.copyTag(), v.owner)) {
				write(p.level().getServer(), s, v);
				n++;
			}
		}
		return n;
	}

	private static void write(MinecraftServer server, ItemStack book, Village v) {
		List<Filterable<Component>> pages = new ArrayList<>();
		for (String page : LedgerText.pages(info(server, v))) pages.add(Filterable.passThrough(Component.literal(page)));
		book.set(DataComponents.WRITTEN_BOOK_CONTENT,
			new WrittenBookContent(Filterable.passThrough(v.name + " Ledger"), v.ownerName, 0, pages, true));
	}

	public static LedgerText.Info info(MinecraftServer server, Village v) {
		List<LedgerText.CitizenLine> census = new ArrayList<>();
		for (Citizen c : v.citizens.values()) {
			census.add(new LedgerText.CitizenLine(c.name, c.profession, c.mood, c.band(), c.housing.housed(),
				c.hungryDays == 0, !c.profession.equals("Unemployed"), c.onStrike));
		}
		String where = v.treasury != null ? "chest at " + v.treasury.toShortString() : "a chest next to the center";
		return new LedgerText.Info(v.name, v.ownerName, VillageService.day(server), v.tier(), v.taxRate,
			v.citizens.size(), v.farmland, v.taxesTotal, v.incomeYesterday, where, census, v.chronicle,
			v.jobsUnlocked, v.taxesUnlocked);
	}
}
