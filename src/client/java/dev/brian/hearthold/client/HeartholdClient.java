package dev.brian.hearthold.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.brian.hearthold.Hearthold;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** "Open Village Menu" key (default V, rebindable in Controls) that sends /village. */
public class HeartholdClient implements ClientModInitializer {
	public static final String KEY_NAME = "key." + Hearthold.MOD_ID + ".open_village";
	public static final String COMMAND = "village";

	private static KeyMapping openKey;

	public static KeyMapping openKey() {
		return openKey;
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Hearthold.id("hearthold"));
		openKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping(KEY_NAME, InputConstants.Type.KEYBOARD, InputConstants.KEY_V, category));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (openKey.consumeClick()) {
				if (mc.player != null && mc.gui.screen() == null) {
					mc.player.connection.sendCommand(COMMAND);
				}
			}
		});
	}
}
