package net.more.weather.mixin.client;

import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.SwayUniform;

/** Updates the wind for the terrain shader together with the camera and the time, which have to match it. */
@Mixin(GlobalSettingsUniform.class)
abstract class GlobalSettingsUniformMixin {
	@Inject(method = "update", at = @At("TAIL"))
	private void moreThanEverWeather$updateSway(int width, int height, double glintAlpha, long gameTime, float worldPartialTicks, int menuBlurRadius,
			Vec3 cameraPos, boolean useRgss, CallbackInfo info) {
		SwayUniform.update(gameTime, worldPartialTicks, cameraPos);
	}
}
