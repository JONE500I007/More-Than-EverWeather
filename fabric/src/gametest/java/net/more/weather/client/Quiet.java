package net.more.weather.client;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.sounds.SoundSource;

/** Tests run while somebody is working, so they make no sound. */
final class Quiet {
	private Quiet() {
	}

	static void mute(ClientGameTestContext context) {
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
	}
}
