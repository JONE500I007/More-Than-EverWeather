package net.more.weather.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.WindEffects;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "tickWeatherEffects", at = @At("HEAD"))
	private void moreThanEverWeather$tickWind(CallbackInfo info) {
		WindEffects.tick((ClientLevel) (Object) this);
	}
}
