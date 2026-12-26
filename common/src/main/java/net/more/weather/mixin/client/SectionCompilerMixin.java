package net.more.weather.mixin.client;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.more.weather.client.PlantSway;

/** Marks the plants of a section while it is built. */
@Mixin(SectionCompiler.class)
abstract class SectionCompilerMixin {
	@Unique
	private static final String TESSELATE = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock("
			+ "Lnet/minecraft/client/renderer/block/BlockQuadOutput;FFFLnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;"
			+ "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/renderer/block/dispatch/BlockStateModel;J)V";

	/** Only used to see the arguments. The model stays the same. */
	@ModifyArg(method = "compile*", at = @At(value = "INVOKE", target = TESSELATE), index = 7)
	private BlockStateModel moreThanEverWeather$beginPlant(BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockPos pos,
			BlockState state, BlockStateModel model, long seed) {
		PlantSway.begin(level, pos, state);
		return model;
	}

	@Inject(method = "compile*", at = @At(value = "INVOKE", target = TESSELATE, shift = At.Shift.AFTER))
	private void moreThanEverWeather$endPlant(CallbackInfoReturnable<SectionCompiler.Results> info) {
		PlantSway.end();
	}
}
