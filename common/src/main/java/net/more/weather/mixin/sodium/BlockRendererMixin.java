package net.more.weather.mixin.sodium;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.more.weather.client.PlantSway;

/** Marks the plants of a section while Sodium builds it. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
abstract class BlockRendererMixin {
	@Unique
	private BlockAndTintGetter moreThanEverWeather$level;

	@Inject(method = "prepare", at = @At("HEAD"))
	private void moreThanEverWeather$keepLevel(@Coerce Object buffers, @Coerce BlockAndTintGetter level, @Coerce Object collector, CallbackInfo info) {
		this.moreThanEverWeather$level = level;
	}

	@Inject(method = "release", at = @At("HEAD"))
	private void moreThanEverWeather$forgetLevel(CallbackInfo info) {
		this.moreThanEverWeather$level = null;
	}

	@Inject(method = "renderModel", at = @At("HEAD"))
	private void moreThanEverWeather$beginPlant(BlockStateModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo info) {
		PlantSway.beginSodium(this.moreThanEverWeather$level, pos, state, origin.getY() + (float) state.getOffset(pos).y);
	}

	@Inject(method = "renderModel", at = @At("RETURN"))
	private void moreThanEverWeather$endPlant(CallbackInfo info) {
		PlantSway.end();
	}
}
