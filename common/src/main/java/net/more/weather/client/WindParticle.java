package net.more.weather.client;

import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;

/** A particle that plays its frames once, and moves at a constant speed until it meets a block. */
class WindParticle extends SingleQuadParticle {
	protected List<TextureAtlasSprite> frames;
	/** Different for each one, so that overlapping ones do not flicker either. */
	private final float lyingHeight = 0.01F + this.random.nextFloat() * 0.02F;
	private Quaternionf lying;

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
			this.showFrameForAge();
			BlockPos pos = BlockPos.containing(this.x, this.y, this.z);
			if (this.level.getBlockState(pos).isCollisionShapeFullBlock(this.level, pos)) {
				this.remove();
			}
		}
	}

	protected final void showFrameForAge() {
		this.setSprite(this.frames.get(Math.min(this.age * this.frames.size() / this.lifetime, this.frames.size() - 1)));
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		// Even a speck covers a lot of the screen when it is right in front of the camera.
		if (camera.position().distanceToSqr(this.x, this.y, this.z) > 1.5) {
			super.extract(state, camera, partialTick);
		}
	}

	/** Draws the picture lying on the ground, just above it so the two do not flicker. */
	protected final void extractLying(QuadParticleRenderState state, Camera camera, float partialTick) {
		if (this.lying == null) {
			// Lies down the way it was seen while falling, and keeps lying like that.
			Quaternionf facing = camera.rotation();
			this.lying = new Quaternionf(0, facing.y, 0, facing.w).normalize().rotateX((float) -Math.PI / 2);
		}
		Vec3 eye = camera.position();
		this.extractRotatedQuad(state, this.lying, (float) (this.x - eye.x), (float) (this.y + this.lyingHeight - eye.y), (float) (this.z - eye.z), partialTick);
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}
}
