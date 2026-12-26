package net.more.weather.mixin.client;

import com.mojang.blaze3d.vertex.SectionBufferBuilder;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.more.weather.client.PlantSway;

/**
 * Writes the marks of plants above the position of their faces, which is packed as {@code z << 16 | y << 8 | x}.
 *
 * <p>The mark goes on every coordinate, but only that of x stays: the others are pushed out of the number when y and z are moved
 * into place. This is the one step that the game shares with Fabric, which writes the faces of its own kind of model by itself.
 */
@Mixin(SectionBufferBuilder.class)
abstract class SectionBufferBuilderMixin {
	@Inject(method = "packPositionChannel", at = @At("RETURN"), cancellable = true)
	private static void moreThanEverWeather$mark(float position, CallbackInfoReturnable<Integer> info) {
		int mark = PlantSway.current();
		if (mark != 0) {
			info.setReturnValue(info.getReturnValueI() | mark << 24);
		}
	}
}
