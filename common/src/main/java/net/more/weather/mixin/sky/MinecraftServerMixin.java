package net.more.weather.mixin.sky;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.sky.SkyKind;
import net.more.weather.sky.SkyState;

/** The weather commands of the game end special weather, even if the game itself sees no difference between the two. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Inject(method = "setWeatherParameters", at = @At("HEAD"))
	private void moreThanEverWeather$endSpecialWeather(int clearTime, int rainTime, boolean raining, boolean thundering, CallbackInfo info) {
		MinecraftServer server = (MinecraftServer) (Object) this;
		SkyState.of(server).setKind(server, SkyKind.NORMAL);
		SkyState.of(server).weatherWasSet();
	}
}
