package dev.brian.hearthold.client;

import dev.brian.hearthold.Hearthold;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;

/** In-game test. Screenshots land in build\run\clientGameTest\screenshots. */
public class HeartholdClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded(Hearthold.MOD_ID)) {
			throw new AssertionError(Hearthold.MOD_ID + " is not loaded");
		}
		if (!FabricLoader.getInstance().isModLoaded("villagerpickup")) {
			throw new AssertionError("villagerpickup is not loaded");
		}
		context.waitForScreen(TitleScreen.class);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitTicks(40);
			context.takeScreenshot("in_world");
		}
	}
}
