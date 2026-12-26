package net.more.weather.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.ClientSky;
import net.more.weather.client.WindEffects;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "tickWeatherEffects", at = @At("HEAD"))
	private void moreThanEverWeather$tickWind(CallbackInfo info) {
		WindEffects.tick((ClientLevel) (Object) this);
	}

	/** Fewer drops of the game itself in a drizzle. It counts them by the square of this. */
	@Redirect(method = "tickWeatherEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
	private float moreThanEverWeather$fewerDrops(ClientLevel level, float partialTick) {
		return level.getRainLevel(partialTick) * (float) Math.sqrt(ClientSky.falling());
	}

	@ModifyArg(method = "tickWeatherEffects", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"), index = 3)
	private float moreThanEverWeather$quieterDrizzle(float volume) {
		return volume * (float) Mth.lerp(ClientSky.falling(), 0.25, 1);
	}
}
