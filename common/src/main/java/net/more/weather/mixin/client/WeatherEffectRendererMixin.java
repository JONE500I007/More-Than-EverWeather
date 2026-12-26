package net.more.weather.mixin.client;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.Precipitation;

/** Replaces the shape of falling rain and snow, so that they can follow the wind. The game still draws them. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	/** Made at the first use, because the values given to fields here do not always get into the constructor of the game. */
	@Unique
	private Precipitation moreThanEverWeather$precipitation;
	@Unique
	private List<WeatherEffectRenderer.ColumnInstance> moreThanEverWeather$snowColumns;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void moreThanEverWeather$extract(ClientLevel level, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState, CallbackInfo info) {
		if (this.moreThanEverWeather$precipitation == null) {
			this.moreThanEverWeather$precipitation = new Precipitation();
		}
		this.moreThanEverWeather$precipitation.extract(level, partialTicks, cameraPos, renderState);
		this.moreThanEverWeather$snowColumns = renderState.snowColumns;
		info.cancel();
	}

	@Inject(method = "prepareInstances", at = @At("HEAD"), cancellable = true)
	private void moreThanEverWeather$build(VertexConsumer builder, List<WeatherEffectRenderer.ColumnInstance> columns, Vec3 cameraPos,
			float maxAlpha, int radius, float intensity, CallbackInfo info) {
		this.moreThanEverWeather$precipitation.build(builder, columns == this.moreThanEverWeather$snowColumns);
		info.cancel();
	}
}
