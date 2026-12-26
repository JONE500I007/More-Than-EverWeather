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

/** A line of wind or of dust, longer than it is high, on an upright plane that points the way the wind blows. */
final class WindStreakParticle extends WindParticle {
	private final Vector3f direction;
	private final int squares;

	WindStreakParticle(ClientLevel level, double x, double y, double z, Wind wind, List<TextureAtlasSprite> frames, int lifetime, float opacity) {
		super(level, x, y, z, frames, lifetime);
		this.direction = new Vector3f((float) wind.x(), 0, (float) wind.z());
		this.squares = Math.max(1, this.sprite.contents().width() / this.sprite.contents().height());
		// One texture pixel is as big as a pixel on a block.
		this.quadSize = 0.5F;
		this.alpha = opacity;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		Vec3 eye = camera.position();
		Vector3f center = new Vector3f(
				(float) (Mth.lerp(partialTick, this.xo, this.x) - eye.x),
				(float) (Mth.lerp(partialTick, this.yo, this.y) - eye.y),
				(float) (Mth.lerp(partialTick, this.zo, this.z) - eye.z));

		// Right in front of the camera a line would fill the screen.
		float visible = Math.clamp((center.length() - 1.5F) / 2.5F, 0, 1);
		if (visible <= 0) {
			return;
		}

		// The picture stands still in the world and never turns to the camera. Particles are only drawn from the front, so from
		// behind the same plane is drawn facing the other way.
		Vector3f right = new Vector3f(this.direction);
		Vector3f up = new Vector3f(0, 1, 0);
		Vector3f normal = right.cross(up, new Vector3f());
		boolean mirrored = normal.dot(center) > 0;
		if (mirrored) {
			right.negate();
			normal.negate();
		}

		Quaternionf rotation = new Quaternionf().setFromNormalized(new Matrix3f(right, up, normal));
		int color = ARGB.colorFromFloat(this.alpha * visible, this.rCol, this.gCol, this.bCol);
		int light = this.getLightCoords(partialTick);
		float u0 = this.sprite.getU0();
		float width = this.sprite.getU1() - u0;
		// Particles can only be drawn as squares, so a long picture is drawn as several next to each other.
		for (int i = 0; i < this.squares; i++) {
			float offset = (i - (this.squares - 1) / 2F) * 2 * this.quadSize;
			float left = u0 + width * (mirrored ? this.squares - i : i) / this.squares;
			float end = u0 + width * (mirrored ? this.squares - i - 1 : i + 1) / this.squares;
			state.add(this.getLayer(),
					center.x + right.x * offset, center.y + right.y * offset, center.z + right.z * offset,
					rotation.x, rotation.y, rotation.z, rotation.w, this.quadSize,
					left, end, this.sprite.getV0(), this.sprite.getV1(), color, light);
		}
	}
}
