package dev.brian.hearthold;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.DataResult;
import dev.brian.hearthold.core.Housing;
import dev.brian.hearthold.core.Memory;
import dev.brian.hearthold.core.TaxRate;
import dev.brian.hearthold.core.Thought;
import dev.brian.hearthold.core.Tier;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class VillageDataCodecTest {
	/** A village with every field set away from its codec default. */
	private static Village fullVillage(UUID owner) {
		Village v = new Village(owner, "Owner", "Testford", new BlockPos(5, 70, -5), 2);
		v.treasury = new BlockPos(6, 70, -5);
		v.taxRate = TaxRate.values()[TaxRate.values().length - 1];
		v.lastProcessedDay = 9;
		v.taxCarry = 0.5;
		v.pendingEmeralds = 4;
		v.incomeYesterday = 7;
		v.taxesTotal = 123;
		v.farmland = 30;
		v.highestTier = Tier.values()[Tier.values().length - 1];
		v.jobsUnlocked = true;
		v.taxesUnlocked = true;
		v.pendingImmigrants = 2;
		Citizen c = new Citizen(UUID.randomUUID(), "Ada", 3);
		c.profession = "Farmer";
		c.level = 2;
		c.mood = 60;
		c.unhappyDays = 1;
		c.hungryDays = 2;
		c.onStrike = true;
		c.memories.add(Memory.of(Thought.NEW_ARRIVAL, 3));
		c.lastThoughts.add("+8 Has a private home");
		c.housing = Housing.PRIVATE;
		c.homeProblem = "No door";
		c.taxesPaid = 11;
		c.child = true;
		c.seen = true;
		v.citizens.put(c.id, c);
		v.log(2, "Testford was founded.");
		v.reservedBeds.add(new BlockPos(7, 70, -6));
		return v;
	}

	private static Tag encode(VillageData d) {
		return VillageData.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
	}

	/** Strict: any decode error (even with a partial result) fails the test. */
	private static VillageData decodeStrict(Tag tag) {
		return VillageData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
	}

	@Test
	void roundTripKeepsEverything() {
		VillageData d = new VillageData();
		Village v = fullVillage(UUID.randomUUID());
		d.villages.put(v.owner, v);
		d.heldBeds.add(new BlockPos(7, 70, -6));

		Tag first = encode(d);
		VillageData back = decodeStrict(first);
		assertEquals(first, encode(back), "re-encoding the decoded data must give the same tag");

		Village w = back.villages.get(v.owner);
		assertEquals(v.name, w.name);
		assertEquals(v.center, w.center);
		assertEquals(v.treasury, w.treasury);
		assertEquals(v.taxRate, w.taxRate);
		assertEquals(v.highestTier, w.highestTier);
		assertEquals(v.pendingImmigrants, w.pendingImmigrants);
		assertEquals(v.taxesTotal, w.taxesTotal);
		assertEquals(v.chronicle, w.chronicle);
		assertEquals(v.reservedBeds, w.reservedBeds);
		assertEquals(d.heldBeds, back.heldBeds);
		Citizen c = v.citizens.values().iterator().next();
		Citizen e = w.citizens.get(c.id);
		assertEquals(c.name, e.name);
		assertEquals(c.mood, e.mood);
		assertEquals(c.housing, e.housing);
		assertEquals(c.memories, e.memories);
		assertEquals(c.lastThoughts, e.lastThoughts);
		assertEquals(c.onStrike, e.onStrike);
		assertEquals(c.child, e.child);
		assertEquals(c.seen, e.seen);
	}

	@Test
	void oneBadVillageDoesNotWipeTheOthersWhenLoadedLikeTheGame() {
		VillageData d = new VillageData();
		Village good = fullVillage(UUID.randomUUID());
		d.villages.put(good.owner, good);
		d.heldBeds.add(new BlockPos(1, 2, 3));
		CompoundTag tag = (CompoundTag) encode(d);
		ListTag villages = tag.getListOrEmpty("villages");
		CompoundTag bad = new CompoundTag();
		bad.putString("name", "Broken"); // no owner, no center
		villages.add(0, bad);
		tag.put("villages", villages);

		// SavedDataStorage loads with parse(...).resultOrPartial(log).orElse(null): a null would mean an empty
		// VillageData (every village wiped). The bad entry must only be skipped.
		DataResult<VillageData> result = VillageData.CODEC.parse(NbtOps.INSTANCE, tag);
		VillageData back = result.resultOrPartial(e -> {}).orElseThrow();
		assertEquals(List.of(good.owner), List.copyOf(back.villages.keySet()));
		assertTrue(back.heldBeds.contains(new BlockPos(1, 2, 3)));
	}
}
