package net.more.weather.mixin.sodium;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.more.weather.client.SwayUniform;

/** Hands the wind to the terrain shader of Sodium. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer", remap = false)
abstract class DefaultChunkRendererMixin {
	@Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lcom/mojang/renderpearl/api/commands/RenderPass;setUniform(Ljava/lang/String;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;)V"))
	private void moreThanEverWeather$setSway(RenderPass renderPass, String name, GpuBufferSlice value) {
		renderPass.setUniform(name, value);
		if (SwayUniform.buffer() != null) {
			renderPass.setUniform(SwayUniform.NAME, SwayUniform.buffer());
		}
	}
}
