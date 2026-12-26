package net.more.weather.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import net.more.weather.wind.SlantedFall;
import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Gusts;
import net.more.weather.wind.WindField.Wind;

/** The wind around the camera. Only used on the render thread. */
public final class ClientWind {
	/** Sideways blocks per block of fall. */
	private static final double MAX_RAIN_SLOPE = 0.55;
	private static final double MAX_SNOW_SLOPE = 0.8;

	private static double pivotY;
	private static double pivotYBefore;

	/** How far storms have carried the clouds beyond the way of calm wind. */
	private static double stormX;
	private static double stormZ;
	private static double stormXBefore;
	private static double stormZBefore;

	private static Wind windNow = new Wind(1, 0, 0);
	private static Gusts gustsNow = WindField.gusts(0);

	private ClientWind() {
	}

	public static Wind at(ClientLevel level, float partialTick) {
		return WindField.at((double) level.getGameTime() + partialTick, level.getRainLevel(partialTick), level.getThunderLevel(partialTick));
	}

	/** Sideways blocks per block of fall. Snow drifts gently in light wind and is swept along in a storm. */
	static double slope(boolean snow, double strength, double gust) {
		return snow ? Math.min(MAX_SNOW_SLOPE, strength * strength * gust) : Math.min(MAX_RAIN_SLOPE, strength * 0.5 * gust);
	}

	/** The wind at a position this tick, with its gusts and eddies. */
	static Wind local(double x, double z) {
		return gustsNow.local(windNow, x, z);
	}

	/** How far the wind has gone. Clouds follow it, each at the speed of its height. */
	static Vec3 travelled(long gameTime, float partialTick) {
		Gusts gusts = WindField.gusts((double) gameTime + partialTick);
		return new Vec3(gusts.travelledX() + Mth.lerp(partialTick, stormXBefore, stormX), 0, gusts.travelledZ() + Mth.lerp(partialTick, stormZBefore, stormZ));
	}

	static void tick(ClientLevel level, Vec3 camera) {
		// Worked out once, because there can be thousands of particles that ask for it.
		windNow = at(level, 1);
		gustsNow = WindField.gusts(level.getGameTime());

		double speed = WindField.stormSpeed(windNow, level.getGameTime());
		stormXBefore = stormX;
		stormZBefore = stormZ;
		stormX += windNow.x() * speed;
		stormZ += windNow.z() * speed;

		// Follows the camera slowly, so rain does not slide sideways each time the player jumps.
		pivotYBefore = pivotY;
		if (Math.abs(camera.y - pivotY) > 16) {
			pivotY = camera.y;
			pivotYBefore = pivotY;
		} else {
			pivotY += (camera.y - pivotY) * 0.05;
		}
	}

	/** The slant of falling rain and snow for one frame. */
	public record Slant(Gusts gusts, Wind wind, Vec3 camera, double pivotY) {
		public static final Slant NONE = new Slant(WindField.gusts(0), new Wind(1, 0, 0), Vec3.ZERO, 0);

		public static Slant create(ClientLevel level, float partialTick, Vec3 camera) {
			return new Slant(WindField.gusts((double) level.getGameTime() + partialTick), at(level, partialTick), camera,
					Mth.lerp(partialTick, pivotYBefore, ClientWind.pivotY));
		}

		private double slopeAt(boolean snow, double x, double z) {
			return slope(snow, this.wind.strength(), this.gusts.at(x, z));
		}

		/**
		 * How far to push a corner of a rain or snow column downwind. Higher corners are pushed upwind, which is where the drops
		 * come from. The position is relative to the camera.
		 */
		public float push(boolean snow, float x, float y, float z) {
			return (float) (this.slopeAt(snow, this.camera.x + x, this.camera.z + z) * (this.pivotY - this.camera.y - y));
		}

		/** The height at which the rain or snow column of a block ends. */
		public int surface(ClientLevel level, int x, int z, int radius) {
			double middleX = x + 0.5;
			double middleZ = z + 0.5;
			int cameraY = Mth.floor(this.camera.y);
			boolean snow = level.getPrecipitationAt(new BlockPos(x, cameraY, z)) == Biome.Precipitation.SNOW;
			double slope = this.slopeAt(snow, middleX, middleZ);
			return SlantedFall.surface(middleX, middleZ, this.wind.x() * slope, this.wind.z() * slope, this.pivotY, cameraY + radius, cameraY - radius,
					(groundX, groundZ) -> level.getHeight(Heightmap.Types.MOTION_BLOCKING, groundX, groundZ));
		}
	}
}
