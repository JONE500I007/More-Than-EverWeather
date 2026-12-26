package net.more.weather.mixin.client;

import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.more.weather.client.SwayShader;

@Mixin(ShaderManager.Configs.class)
abstract class ShaderConfigsMixin {
	@Inject(method = "getShader", at = @At("RETURN"), cancellable = true)
	private void moreThanEverWeather$addSway(Identifier id, ShaderType type, CallbackInfoReturnable<String> info) {
		if (type != ShaderType.VERTEX || info.getReturnValue() == null) {
			return;
		}
		if (id.equals(Identifier.withDefaultNamespace("core/terrain"))) {
			info.setReturnValue(SwayShader.patch(info.getReturnValue()));
		} else if (id.equals(Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque"))) {
			info.setReturnValue(SwayShader.patchSodium(info.getReturnValue()));
		}
	}
}
