package net.more.weather.client;

import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;

/** Something light that is carried along by the wind, playing its frames once. */
class WindParticle extends SingleQuadParticle {
	private final List<TextureAtlasSprite> frames;

	WindParticle(ClientLevel level, double x, double y, double z, List<TextureAtlasSprite> frames, int lifetime) {
		super(level, x, y, z, frames.getFirst());
		this.frames = frames;
		this.lifetime = lifetime;
		this.friction = 1;
		this.hasPhysics = false;
	}

	void scaleTo(float halfSize) {
		this.quadSize = halfSize;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.isAlive()) {
			this.setSprite(this.frames.get(Math.min(this.age * this.frames.size() / this.lifetime, this.frames.size() - 1)));
			BlockPos pos = BlockPos.containing(this.x, this.y, this.z);
			if (this.level.getBlockState(pos).isCollisionShapeFullBlock(this.level, pos)) {
				this.remove();
			}
		}
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}
}
