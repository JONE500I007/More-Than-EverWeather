package net.more.weather.mixin.client;

import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.ClientWind.Slant;

/** Slants rain and snow with the wind by moving the corners of each column sideways, more the higher they are. */
@Mixin(WeatherEffectRenderer.class)
abstract class WeatherEffectRendererMixin {
	@Unique
	private static final String ADD_VERTEX = "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;";

	@Unique
	private Slant moreThanEverWeather$slant = Slant.NONE;
	@Unique
	private List<WeatherEffectRenderer.ColumnInstance> moreThanEverWeather$snowColumns = List.of();
	@Unique
	private boolean moreThanEverWeather$snow;
	@Unique
	private float moreThanEverWeather$push;

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void moreThanEverWeather$readWind(ClientLevel level, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState, CallbackInfo info) {
		this.moreThanEverWeather$slant = Slant.create(level, partialTicks, cameraPos);
		this.moreThanEverWeather$snowColumns = renderState.snowColumns;
	}

	@Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
	private int moreThanEverWeather$endAtSurface(ClientLevel level, Heightmap.Types type, int x, int z,
			ClientLevel sameLevel, float partialTicks, Vec3 cameraPos, WeatherRenderState renderState) {
		return this.moreThanEverWeather$slant.surface(level, x, z, renderState.radius);
	}

	@Inject(method = "prepareInstances", at = @At("HEAD"))
	private void moreThanEverWeather$chooseKind(VertexConsumer builder, List<WeatherEffectRenderer.ColumnInstance> columns, Vec3 cameraPos,
			float maxAlpha, int radius, float intensity, CallbackInfo info) {
		this.moreThanEverWeather$snow = columns == this.moreThanEverWeather$snowColumns;
	}

	@ModifyArg(method = "prepareInstances", at = @At(value = "INVOKE", target = ADD_VERTEX), index = 0)
	private float moreThanEverWeather$slantX(float x, float y, float z) {
		Slant slant = this.moreThanEverWeather$slant;
		this.moreThanEverWeather$push = slant.push(this.moreThanEverWeather$snow, x, y, z);
		return x + (float) slant.wind().x() * this.moreThanEverWeather$push;
	}

	/** Runs right after slantX for the same corner. The x it could ask for has already been moved, so it reuses the push. */
	@ModifyArg(method = "prepareInstances", at = @At(value = "INVOKE", target = ADD_VERTEX), index = 2)
	private float moreThanEverWeather$slantZ(float z) {
		return z + (float) this.moreThanEverWeather$slant.wind().z() * this.moreThanEverWeather$push;
	}
}
