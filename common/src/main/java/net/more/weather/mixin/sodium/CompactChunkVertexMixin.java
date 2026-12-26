package net.more.weather.mixin.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.more.weather.client.PlantSway;

/** Writes how high a corner is above the root into the 4 bits that are left over from its position. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex", remap = false)
abstract class CompactChunkVertexMixin {
	@Inject(method = "packPositionHi", at = @At("RETURN"), cancellable = true)
	private static void moreThanEverWeather$lowerBits(int x, int y, int z, CallbackInfoReturnable<Integer> info) {
		int height = moreThanEverWeather$height(y);
		if (height != 0) {
			info.setReturnValue(info.getReturnValueI() | (height & 3) << 30);
		}
	}

	@Inject(method = "packPositionLo", at = @At("RETURN"), cancellable = true)
	private static void moreThanEverWeather$upperBits(int x, int y, int z, CallbackInfoReturnable<Integer> info) {
		int height = moreThanEverWeather$height(y);
		if (height != 0) {
			info.setReturnValue(info.getReturnValueI() | height >> 2 << 30);
		}
	}

	/** Sodium packs positions from -8 to 24 into 20 bits. */
	@Unique
	private static int moreThanEverWeather$height(int y) {
		return PlantSway.sodiumHeight(y * (32F / (1 << 20)) - 8);
	}
}
