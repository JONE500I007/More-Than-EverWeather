package net.more.weather.mixin.sodium;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.SwayShader;
import net.more.weather.client.SwayUniform;

/** Lets the terrain shader of Sodium use the wind. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines", remap = false)
abstract class SodiumTerrainPipelinesMixin {
	@Shadow
	@Final
	@Mutable
	public static BindGroupLayout BIND_GROUP;

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void moreThanEverWeather$addSway(CallbackInfo info) {
		BIND_GROUP = SwayUniform.addTo(BIND_GROUP);
		SwayShader.setSodiumReady();
	}
}
