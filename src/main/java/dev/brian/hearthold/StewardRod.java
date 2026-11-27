package dev.brian.hearthold;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * The Steward's Rod: a vanilla stick with a glint, tagged in CUSTOM_DATA (no new item).
 * Right-click a chest/barrel: treasury. Right-click a bed: reserve it for players. Right-click a bell: move the center.
 */
public final class StewardRod {
	private StewardRod() {}

	static final String KEY = "hearthold_rod";

	public static ItemStack create() {
		ItemStack s = new ItemStack(Items.STICK);
		CustomData.update(DataComponents.CUSTOM_DATA, s, root -> root.put(KEY, new CompoundTag()));
		s.set(DataComponents.CUSTOM_NAME, Component.literal("Steward's Rod")
			.withStyle(Style.EMPTY.withItalic(false).withColor(ChatFormatting.GOLD)));
		s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		s.set(DataComponents.LORE, new ItemLore(List.of(
			lore("Right-click a chest or barrel: treasury"),
			lore("Right-click a bed: reserve it for you"),
			lore("Right-click a bell: village center"))));
		return s;
	}

	private static Component lore(String s) {
		return Component.literal(s).withStyle(Style.EMPTY.withItalic(false).withColor(ChatFormatting.GRAY));
	}

	public static boolean isRod(ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.STICK)) return false;
		CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
		return cd != null && cd.copyTag().getCompound(KEY).isPresent();
	}

	/** Registers the right-click handler. (Implemented by the rod/bed agent.) */
	public static void register() {
	}
}
