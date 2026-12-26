package net.more.weather.mixin.client;

import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.more.weather.client.SwayUniform;

/** Hands the wind to the terrain shader. */
@Mixin(ChunkSectionsToRender.class)
abstract class ChunkSectionsToRenderMixin {
	@ModifyVariable(method = "renderLayers", at = @At("HEAD"), argsOnly = true)
	private RenderPass moreThanEverWeather$setSway(RenderPass renderPass) {
		if (SwayUniform.buffer() != null) {
			renderPass.setUniform(SwayUniform.NAME, SwayUniform.buffer());
		}
		return renderPass;
	}
}
