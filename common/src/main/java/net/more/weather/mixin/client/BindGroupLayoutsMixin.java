package net.more.weather.mixin.client;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import net.minecraft.client.renderer.BindGroupLayouts;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.SwayUniform;

/** Lets the terrain shader use the wind. */
@Mixin(BindGroupLayouts.class)
abstract class BindGroupLayoutsMixin {
	@Shadow
	@Final
	@Mutable
	public static BindGroupLayout TERRAIN_INFO;

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void moreThanEverWeather$addSway(CallbackInfo info) {
		TERRAIN_INFO = SwayUniform.addTo(TERRAIN_INFO);
	}
}
