package net.more.weather.client;

import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where a raindrop hits: a ring lying on water, or a splash standing out from the surface that turns only around it. */
final class SplashParticle extends WindParticle {
	/** The most that a splash leans over, as sideways blocks per block away from the surface. */
	private static final double MAX_LEAN = 1.2;

	private final Vector3f away;
	/** Where the splash stands up to. */
	private final Vector3f lean;
	private final boolean flat;
	private final int light;

	/** @param fall the way of the drop. The splash jumps back along it, so it leans over by the same angle. */
	SplashParticle(ClientLevel level, Vec3 hit, Direction face, Vec3 fall, boolean flat, List<TextureAtlasSprite> frames) {
		super(level, hit.x, hit.y, hit.z, frames, flat ? 10 : frames.size() * 3 / 2);
		this.away = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
		this.lean = new Vector3f(this.away);
		double into = -fall.dot(face.getUnitVec3());
		Vec3 along = fall.add(face.getUnitVec3().scale(into));
		if (into > 0.001 && along.lengthSqr() > 0.0001) {
			this.lean.sub(along.scale(Math.min(1 / into, MAX_LEAN / along.length())).toVector3f()).normalize();
		}
		this.flat = flat;
		this.quadSize = flat ? 0.3F + this.random.nextFloat() * 0.15F : 0.35F + this.random.nextFloat() * 0.15F;
		// The light in front of the surface, not inside the block.
		this.light = LightCoordsUtil.getLightCoords(level, BlockPos.containing(hit.add(face.getStepX() * 0.1, face.getStepY() * 0.1, face.getStepZ() * 0.1)));
	}

	void enlarge(float factor) {
		this.quadSize *= factor;
	}

	Vector3f lean() {
		return this.lean;
	}

	Vector3f face() {
		return this.away;
	}

	@Override
	public void tick() {
		if (this.age++ >= this.lifetime) {
			this.remove();
		} else {
			this.showFrameForAge();
		}
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return this.light;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		Vec3 eye = camera.position();
		Vector3f center = new Vector3f((float) (this.x - eye.x), (float) (this.y - eye.y), (float) (this.z - eye.z));
		Vector3f right;
		Vector3f up;
		Vector3f normal;
		if (this.flat) {
			// Just above the surface, so the two do not flicker.
			center.fma(0.02F, this.away);
			normal = new Vector3f(this.away);
			right = new Vector3f(1, 0, 0);
			up = normal.cross(right, new Vector3f());
		} else {
			up = new Vector3f(this.lean);
			right = center.cross(up, new Vector3f());
			if (right.lengthSquared() < 1.0E-4F) {
				return;
			}
			right.normalize();
			normal = right.cross(up, new Vector3f());
			center.fma(this.quadSize, up);
			// The lower corner of a picture that leans would be in the ground.
			float aside = up.dot(this.away);
			center.fma(0.35F * this.quadSize * (float) Math.sqrt(Math.max(0, 1 - aside * aside)), this.away);
		}
		this.extractRotatedQuad(state, new Quaternionf().setFromNormalized(new Matrix3f(right, up, normal)), center.x, center.y, center.z, partialTick);
	}
}
