package net.more.weather.mixin.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.WeatherAttributes.WeatherAccess;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.more.weather.client.ClientSky;

/** Makes the light and the colours of the sky darker when it is overcast, without telling the game that it rains. */
@Mixin(EnvironmentAttributeSystem.class)
abstract class EnvironmentAttributeSystemMixin {
	@Redirect(method = "addDynamicLayers", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/attribute/WeatherAttributes$WeatherAccess;from(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/attribute/WeatherAttributes$WeatherAccess;"))
	private static WeatherAccess moreThanEverWeather$addGloom(Level level) {
		WeatherAccess access = WeatherAccess.from(level);
		if (!(level instanceof ClientLevel)) {
			return access;
		}
		return new WeatherAccess() {
			@Override
			public float rainLevel() {
				return Math.max(access.thunderLevel(), ClientSky.gloom(access.rainLevel()));
			}

			@Override
			public float thunderLevel() {
				return access.thunderLevel();
			}
		};
	}
}
