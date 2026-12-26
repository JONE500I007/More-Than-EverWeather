package net.more.weather.mixin.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.more.weather.client.PlantSway;

/** Writes the kind of plant and how open it is into the 5 bits of the material that Sodium does not use. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.vertex.builder.ChunkMeshBufferBuilder", remap = false)
abstract class ChunkMeshBufferBuilderMixin {
	@ModifyVariable(method = "push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V", at = @At("HEAD"),
			argsOnly = true)
	private int moreThanEverWeather$mark(int material) {
		return material | PlantSway.current() >> 3 << 3;
	}
}
