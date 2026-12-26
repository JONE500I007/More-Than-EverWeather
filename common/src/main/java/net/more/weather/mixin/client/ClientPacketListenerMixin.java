package net.more.weather.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.ClientSky;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	/** The game only gets to the end of this method on the main thread. */
	@Inject(method = "handleGameEvent", at = @At("TAIL"))
	private void moreThanEverWeather$receiveSky(ClientboundGameEventPacket packet, CallbackInfo info) {
		if (Minecraft.getInstance().level != null) {
			ClientSky.receive(Minecraft.getInstance().level, packet);
		}
	}
}
