package dev.brian.hearthold;

import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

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

	/** Registers the right-click handler. */
	public static void register() {
		UseBlockCallback.EVENT.register(StewardRod::onUseBlock);
	}

	private enum Target { TREASURY, BED, BELL, NONE }

	/**
	 * Runs on both sides. The client only knows the rod and the block, so it returns SUCCESS for rod targets
	 * (the chest/bed/bell is not used and the packet still reaches the server); the server does the work.
	 */
	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !isRod(player.getItemInHand(hand))) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		Target target = targetOf(level, pos, state);
		if (target == Target.NONE) return InteractionResult.PASS;
		if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

		Optional<Village> ov = VillageService.villageOf(sp);
		if (ov.isEmpty()) {
			sp.sendSystemMessage(VillageService.error("Found a village first with /village."));
			return InteractionResult.FAIL;
		}
		Village v = ov.get();
		MinecraftServer server = level.getServer();
		switch (target) {
			case TREASURY -> {
				if (level.dimension() != Level.OVERWORLD) {
					sp.sendSystemMessage(VillageService.error("The treasury must be in the Overworld."));
					return InteractionResult.FAIL;
				}
				long day = VillageService.day(server);
				if (sp.isShiftKeyDown() && pos.equals(v.treasury)) {
					v.treasury = null;
					v.log(day, "The treasury moved back next to the center.");
					sp.sendSystemMessage(VillageService.info("Treasury cleared: taxes go to the chest next to the center."));
				} else {
					v.treasury = pos.immutable();
					v.log(day, "The treasury moved to " + pos.toShortString() + ".");
					sp.sendSystemMessage(VillageService.info("Treasury set to " + pos.toShortString() + "."));
				}
			}
			case BED -> {
				if (level.dimension() != Level.OVERWORLD) {
					sp.sendSystemMessage(VillageService.error("Only Overworld beds can be reserved."));
					return InteractionResult.FAIL;
				}
				BlockPos head = BedGuard.bedHead(level, pos);
				if (v.reservedBeds.remove(head)) {
					sp.sendSystemMessage(VillageService.info("Bed released: villagers may claim it."));
				} else {
					Optional<Village> foreign = VillageData.get(server).foreignVillageAt(sp.getUUID(), head);
					if (foreign.isPresent()) {
						sp.sendSystemMessage(VillageService.insideForeign(foreign.get(), "reserve a bed"));
						return InteractionResult.FAIL;
					}
					v.reservedBeds.add(head);
					sp.sendSystemMessage(VillageService.info("Bed reserved: villagers won't claim it."));
				}
				VillageData.get(server).setDirty();
				BedGuard.tick(server);
			}
			case BELL -> sp.sendSystemMessage(VillageService.setCenter(sp, pos));
			default -> {
				return InteractionResult.PASS;
			}
		}
		VillageData.get(server).setDirty();
		level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
		return InteractionResult.SUCCESS;
	}

	private static Target targetOf(Level level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof AbstractBedBlock) return Target.BED;
		if (state.getBlock() instanceof BellBlock) return Target.BELL;
		BlockEntity be = level.getBlockEntity(pos);
		if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) return Target.TREASURY;
		return Target.NONE;
	}
}
