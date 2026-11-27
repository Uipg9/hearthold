package dev.brian.hearthold;

import dev.brian.hearthold.core.Memory;
import dev.brian.hearthold.core.Thought;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.EntityHitResult;

/** Citizen lifecycle events: strike blocks trading, deaths and conversions, first placement. */
public final class CitizenEvents {
	private CitizenEvents() {}

	public static void register() {
		UseEntityCallback.EVENT.register(CitizenEvents::onUseEntity);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> onDeath(entity));
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, params) -> onConversion(previous, converted));
		ServerEntityEvents.ENTITY_LOAD.register(CitizenEvents::onLoad);
	}

	/**
	 * A striking citizen refuses to trade. Server only (the client doesn't know the strike state): returning
	 * FAIL there stops the vanilla interaction, so the trade screen is never opened. Sneak+use is left alone
	 * so Villager Pickup still works, and name tags go through. One click sends both INTERACT_AT (hit != null)
	 * and INTERACT (hit == null): both are blocked, feedback is only given once.
	 */
	static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity,
			EntityHitResult hit) {
		if (level.isClientSide() || !(entity instanceof Villager villager) || player.isShiftKeyDown()) {
			return InteractionResult.PASS;
		}
		Citizen c = citizenOf(level.getServer(), villager);
		if (c == null || !c.onStrike || villager.isBaby()) return InteractionResult.PASS;
		if (player.getItemInHand(hand).is(Items.NAME_TAG)) return InteractionResult.PASS;
		if (hit == null && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp) {
			sp.sendOverlayMessage(Component.literal(c.name + " is unhappy and refuses to work."));
			level.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 1.0F);
		}
		return InteractionResult.FAIL;
	}

	/** A citizen died: drop it from the village and let the neighbours mourn. */
	static void onDeath(LivingEntity entity) {
		if (entity instanceof Villager villager) lose(villager, "died");
	}

	/** A citizen turned into another mob (lightning -> witch, zombie infection -> zombie villager). */
	static void onConversion(Mob previous, Mob converted) {
		if (!(previous instanceof Villager villager)) return;
		String into = converted instanceof Witch ? "a witch"
			: converted instanceof ZombieVillager ? "a zombie villager"
			: converted.getType().getDescription().getString();
		lose(villager, "was lost (turned into " + into + ")");
	}

	/**
	 * Removes the villager's citizen from its village, logs "{@code <name> <what>.}" and lets the neighbours
	 * mourn. A no-op once the citizen is gone, so death + conversion of the same villager is handled once.
	 */
	private static void lose(Villager villager, String what) {
		if (!(villager.level() instanceof ServerLevel level)) return;
		CitizenTag tag = CitizenTag.of(villager);
		if (tag == null) return;
		MinecraftServer server = level.getServer();
		VillageData data = VillageData.get(server);
		Optional<Village> ov = data.villageOf(tag);
		if (ov.isEmpty()) return;
		Village v = ov.get();
		Citizen dead = v.citizens.remove(tag.citizen());
		long day = VillageService.day(server);
		v.log(day, dead.name + " " + what + ".");
		for (Citizen c : v.citizens.values()) c.memories.add(Memory.of(Thought.SAW_DEATH, day));
		data.setDirty();
		ServerPlayer owner = server.getPlayerList().getPlayer(v.owner);
		if (owner != null) owner.sendSystemMessage(VillageService.error(dead.name + " of " + v.name + " " + what + "."));
	}

	/** First placement marks the citizen as moved in; tags of removed citizens are cleared. */
	static void onLoad(Entity entity, ServerLevel level) {
		if (!(entity instanceof Villager villager)) return;
		CitizenTag tag = CitizenTag.of(villager);
		if (tag == null) return;
		MinecraftServer server = level.getServer();
		VillageData data = VillageData.get(server);
		Optional<Village> ov = data.villageOf(tag);
		if (ov.isEmpty()) {
			CitizenTag.clear(villager);
			return;
		}
		Village v = ov.get();
		Citizen c = v.citizens.get(tag.citizen());
		if (c.seen) return;
		c.seen = true;
		v.jobsUnlocked = true;
		v.log(VillageService.day(server), c.name + " moved in.");
		data.setDirty();
	}

	/** The saved citizen behind this villager, or null if it isn't a (current) citizen. */
	static Citizen citizenOf(MinecraftServer server, Villager villager) {
		CitizenTag tag = CitizenTag.of(villager);
		if (tag == null || server == null) return null;
		return VillageData.get(server).villageOf(tag).map(v -> v.citizens.get(tag.citizen())).orElse(null);
	}
}
