package net.more.weather.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.ClientSky;
import net.more.weather.client.Landings;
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

	/** The game's own splashes follow the settings as well. Its sound of rain does not depend on them. */
	@Redirect(method = "tickWeatherEffects", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
	private void moreThanEverWeather$fewerSplashes(ClientLevel level, ParticleOptions particle, double x, double y, double z, double speedX, double speedY, double speedZ) {
		if (particle != ParticleTypes.RAIN || level.getRandom().nextFloat() < Landings.shareOfGame()) {
			level.addParticle(particle, x, y, z, speedX, speedY, speedZ);
		}
	}

	@ModifyArg(method = "tickWeatherEffects", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;playLocalSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"), index = 3)
	private float moreThanEverWeather$quieterDrizzle(float volume) {
		return volume * (float) Mth.lerp(ClientSky.falling(), 0.25, 1);
	}
}
