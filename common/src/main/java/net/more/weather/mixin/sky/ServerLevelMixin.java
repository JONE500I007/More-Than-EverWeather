package net.more.weather.mixin.sky;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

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
		SkyState state = SkyState.of(level.getServer());
		state.check(level.getServer(), level.getWeatherData());
		// All dimensions share this weather.
		if (level.dimension() == Level.OVERWORLD) {
			state.tick(level, level.getWeatherData());
		}
	}

	@Inject(method = "wakeUpAllPlayers", at = @At("HEAD"))
	private void moreThanEverWeather$drawWeatherAfterSleep(CallbackInfo info) {
		SkyState.of(((ServerLevel) (Object) this).getServer()).wakeUp();
	}
}
