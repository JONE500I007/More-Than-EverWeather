package net.more.weather.mixin.sky;

import net.minecraft.server.level.ServerLevel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.sky.SkyState;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "advanceWeatherCycle", at = @At("TAIL"))
	private void moreThanEverWeather$checkSpecialWeather(CallbackInfo info) {
		ServerLevel level = (ServerLevel) (Object) this;
		SkyState.of(level.getServer()).check(level.getServer(), level.getWeatherData());
	}
}
