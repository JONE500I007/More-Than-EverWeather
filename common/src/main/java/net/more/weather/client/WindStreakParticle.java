package net.more.weather.client;

import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.more.weather.wind.WindField.Wind;

/** A line of wind, three times as long as it is high, that points the way the wind blows from every viewing angle. */
final class WindStreakParticle extends WindParticle {
	private static final int SQUARES = 3;

	private final Vector3f direction;

	WindStreakParticle(ClientLevel level, double x, double y, double z, Wind wind, List<TextureAtlasSprite> frames, int lifetime) {
		super(level, x, y, z, frames, lifetime);
		this.direction = new Vector3f((float) wind.x(), 0, (float) wind.z());
		// One texture pixel is as big as a pixel on a block.
		this.quadSize = 0.5F;
		this.alpha = 0.8F;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		Vec3 eye = camera.position();
		Vector3f center = new Vector3f(
				(float) (Mth.lerp(partialTick, this.xo, this.x) - eye.x),
				(float) (Mth.lerp(partialTick, this.yo, this.y) - eye.y),
				(float) (Mth.lerp(partialTick, this.zo, this.z) - eye.z));

		float distance = center.length();
		// Turn around the wind direction until the picture faces the camera.
		Vector3f normal = center.negate(new Vector3f()).normalize();
		normal.sub(this.direction.mul(normal.dot(this.direction), new Vector3f()));
		float facing = normal.length();
		// Looking straight along the wind there is only an edge to see, and right in front of the camera a line would fill the screen.
		float visible = Math.clamp((facing - 0.15F) / 0.25F, 0, 1) * Math.clamp((distance - 1.5F) / 2.5F, 0, 1);
		if (visible <= 0) {
			return;
		}
		normal.div(facing);

		Vector3f right = new Vector3f(this.direction);
		Vector3f up = normal.cross(right, new Vector3f());
		// From the other side the picture would be upside down, so turn it round and mirror it instead.
		boolean mirrored = up.y < 0;
		if (mirrored) {
			right.negate();
			up.negate();
		}

		Quaternionf rotation = new Quaternionf().setFromNormalized(new Matrix3f(right, up, normal));
		int color = ARGB.colorFromFloat(this.alpha * visible, this.rCol, this.gCol, this.bCol);
		int light = this.getLightCoords(partialTick);
		float u0 = this.sprite.getU0();
		float width = this.sprite.getU1() - u0;
		// Particles can only be drawn as squares, so the picture is drawn as three next to each other.
		for (int i = 0; i < SQUARES; i++) {
			float offset = (i - (SQUARES - 1) / 2F) * 2 * this.quadSize;
			float left = u0 + width * (mirrored ? SQUARES - i : i) / SQUARES;
			float end = u0 + width * (mirrored ? SQUARES - i - 1 : i + 1) / SQUARES;
			state.add(this.getLayer(),
					center.x + right.x * offset, center.y + right.y * offset, center.z + right.z * offset,
					rotation.x, rotation.y, rotation.z, rotation.w, this.quadSize,
					left, end, this.sprite.getV0(), this.sprite.getV1(), color, light);
		}
	}
}
