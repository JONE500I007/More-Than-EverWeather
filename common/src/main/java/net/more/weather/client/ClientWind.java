package net.more.weather.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Gusts;
import net.more.weather.wind.WindField.Wind;

/** The wind around the camera. Only used on the render thread. */
public final class ClientWind {
	/** Sideways blocks per block of fall. Kept below 1 so rain does not reach far under roofs. */
	private static final float MAX_RAIN_SLOPE = 0.55F;
	private static final float RAIN_SLOPE = 0.5F;
	private static final float MAX_SNOW_SLOPE = 0.8F;
	/** How much of the slope is left when the camera is under a roof, so rain does not lean in through the walls. */
	private static final float SHELTERED = 0.25F;

	private static float exposure = 1;
	private static float exposureBefore = 1;
	private static double pivotY;
	private static double pivotYBefore;

	private ClientWind() {
	}

	public static Wind at(ClientLevel level, float partialTick) {
		return WindField.at((double) level.getGameTime() + partialTick, level.getRainLevel(partialTick), level.getThunderLevel(partialTick));
	}

	/** Sideways blocks per block of fall for rain in the open at a position. */
	static double rainSlope(ClientLevel level, double x, double z) {
		double gust = WindField.gust(level.getGameTime(), x, z);
		return Math.min(MAX_RAIN_SLOPE, at(level, 1).strength() * RAIN_SLOPE * gust);
	}

	static void tick(ClientLevel level, Vec3 camera) {
		exposureBefore = exposure;
		exposure += ((level.canSeeSky(BlockPos.containing(camera)) ? 1 : SHELTERED) - exposure) * 0.1F;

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
	public record Slant(Gusts gusts, double windX, double windZ, float rainSlope, float snowSlope, Vec3 camera, double pivotY) {
		public static final Slant NONE = new Slant(WindField.gusts(0), 0, 0, 0, 0, Vec3.ZERO, 0);

		public static Slant create(ClientLevel level, float partialTick, Vec3 camera) {
			Wind wind = at(level, partialTick);
			float strength = (float) wind.strength();
			float open = Mth.lerp(partialTick, exposureBefore, exposure);
			// Snow drifts gently in light wind and is swept along in a storm.
			return new Slant(WindField.gusts((double) level.getGameTime() + partialTick), wind.x(), wind.z(),
					strength * RAIN_SLOPE * open, strength * strength * open,
					camera, Mth.lerp(partialTick, pivotYBefore, ClientWind.pivotY));
		}

		/**
		 * How far to push a corner of a rain or snow column downwind. Higher corners are pushed upwind, which is where the drops
		 * come from. All positions are relative to the camera.
		 */
		public float push(boolean snow, float x, float y, float z) {
			double gust = this.gusts.at(this.camera.x + x, this.camera.z + z);
			double slope = snow ? Math.min(MAX_SNOW_SLOPE, this.snowSlope * gust) : Math.min(MAX_RAIN_SLOPE, this.rainSlope * gust);
			return (float) (slope * (this.pivotY - this.camera.y - y));
		}
	}
}
