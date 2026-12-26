package net.more.weather.client;

import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;

/**
 * The last stretch of a snowflake's fall. On top of a block it sinks in a little and fades, while the flake that stays lying
 * there fades in, so that nothing appears or disappears at once. Against the side of a block it just stays. Then it melts.
 */
final class SnowflakeParticle extends WindParticle {
	private static final double FALL_SPEED = 0.05;
	private static final int APPEAR_TICKS = 20;
	private static final int SINK_TICKS = 16;
	private static final double SINK_DEPTH = 0.05;
	private static final int LIE_DOWN_TICKS = 14;
	private static final int MELT_TICKS = 70;

	private final Solids solids;
	private final Vec3 start;
	private final Vec3 end;
	private final Direction face;
	private final boolean onWater;
	private final int fallTicks;
	private final int stayTicks;
	private final double sway;

	/**
	 * @param distance how many blocks above the landing place it appears
	 * @param fall where it moves for each block of fall
	 */
	SnowflakeParticle(ClientLevel level, Vec3 end, Direction face, Vec3 fall, double distance, boolean onWater, TextureAtlasSprite sprite) {
		super(level, end.x - fall.x * distance, end.y - fall.y * distance, end.z - fall.z * distance, List.of(sprite), 1);
		this.solids = new Solids(level);
		this.start = new Vec3(this.x, this.y, this.z);
		this.end = end.add(face.getStepX() * 0.03, face.getStepY() * 0.01, face.getStepZ() * 0.03);
		this.face = face;
		this.onWater = onWater;
		this.fallTicks = Math.max(1, (int) (distance / FALL_SPEED));
		// Around the time that is set, but not the same for all.
		int shortest = Settings.SNOWFLAKE_TIME.get() * 40 / 3;
		this.stayTicks = shortest + this.random.nextInt(shortest + 1);
		this.lifetime = this.fallTicks + (onWater ? SINK_TICKS : this.stayTicks + MELT_TICKS);
		this.sway = this.random.nextDouble() * 2 * Math.PI;
		this.quadSize = 7 * 0.03F;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;
		if (this.age++ >= this.lifetime) {
			this.remove();
			return;
		}

		if (this.age == this.fallTicks && !this.onWater && this.random.nextInt(3) == 0) {
			List<TextureAtlasSprite> poof = WindSprites.SNOW_POOF.get();
			if (!poof.isEmpty()) {
				SplashParticle splash = new SplashParticle(this.level, this.end, this.face, Vec3.ZERO, false, poof);
				splash.scaleTo(0.25F);
				Minecraft.getInstance().particleEngine.add(splash);
			}
		}

		if (this.hasLanded()) {
			this.setPos(this.end.x, this.end.y, this.end.z);
			// Gone when the block is taken away, or when snow or another block covers it.
			boolean held = this.solids.at(this.x - this.face.getStepX() * 0.1, this.y - this.face.getStepY() * 0.1, this.z - this.face.getStepZ() * 0.1);
			if (!held || this.solids.at(this.x, this.y + 0.005, this.z)) {
				this.remove();
			}
		} else {
			double done = (double) this.age / this.fallTicks;
			// Swaying stops at the end of the fall, so that it lands exactly on the surface.
			double aside = Math.sin(this.sway + this.age * 0.15) * 0.12 * (1 - done);
			double nextX = Mth.lerp(done, this.start.x, this.end.x) + aside;
			double nextZ = Mth.lerp(done, this.start.z, this.end.z) + aside;
			double nextY = Mth.lerp(done, this.start.y, this.end.y);
			if (!this.solids.at(nextX, nextY, nextZ)) {
				this.setPos(nextX, nextY, nextZ);
			}
		}
	}

	boolean hasLanded() {
		return this.age >= this.fallTicks;
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
		float time = this.age + partialTick;
		float landed = time - this.fallTicks;
		float appeared = smooth(time / Math.min(APPEAR_TICKS, this.fallTicks));
		float left = 1 - smooth((landed - this.stayTicks) / MELT_TICKS);
		if (!this.hasLanded() || this.face != Direction.UP) {
			this.alpha = appeared * left;
			super.extract(state, camera, partialTick);
			return;
		}

		if (!this.onWater) {
			this.alpha = smooth(landed / LIE_DOWN_TICKS) * left;
			this.extractLying(state, camera, partialTick);
		}
		float sunk = landed / SINK_TICKS;
		if (sunk < 1) {
			this.alpha = 1 - smooth(sunk);
			Vec3 eye = camera.position();
			this.extractRotatedQuad(state, new Quaternionf(camera.rotation()), (float) (this.end.x - eye.x),
					(float) (this.end.y - SINK_DEPTH * sunk - eye.y), (float) (this.end.z - eye.z), partialTick);
		}
	}

	/** Goes from 0 to 1 without a sudden start or stop. */
	private static float smooth(float progress) {
		float t = Math.clamp(progress, 0F, 1F);
		return t * t * (3 - 2 * t);
	}
}
