package dev.brian.hearthold;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Persistent entity attachment marking a villager as a citizen of {@code owner}'s village. It is saved
 * with the entity, so it survives Villager Pickup's capture/release (which drops the entity UUID).
 */
public record CitizenTag(UUID owner, UUID citizen) {
	public static final Codec<CitizenTag> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.CODEC.fieldOf("owner").forGetter(CitizenTag::owner),
		UUIDUtil.CODEC.fieldOf("citizen").forGetter(CitizenTag::citizen)
	).apply(i, CitizenTag::new));

	public static final AttachmentType<CitizenTag> TYPE = AttachmentRegistry.createPersistent(Hearthold.id("citizen"), CODEC);

	/** Forces class loading so the attachment is registered during init. */
	public static void register() {
	}

	public static CitizenTag of(Villager v) {
		return v.getAttached(TYPE);
	}

	public static void set(Villager v, CitizenTag tag) {
		v.setAttached(TYPE, tag);
	}

	public static void clear(Villager v) {
		v.removeAttached(TYPE);
	}
}
