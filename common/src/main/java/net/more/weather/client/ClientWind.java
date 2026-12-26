package net.more.weather.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.more.weather.sky.SkyWind;
import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Gusts;
import net.more.weather.wind.WindField.Wind;

/** The wind around the camera. Only used on the render thread. */
public final class ClientWind {
	/** Sideways blocks per block of fall. */
	private static final double MAX_RAIN_SLOPE = 0.55;
	private static final double MAX_SNOW_SLOPE = 0.8;
	/** Added to those in the strongest wind, where rain falls very slanted and snow almost flies. */
	private static final double STORM_RAIN_SLOPE = 1.1;
	private static final double STORM_SNOW_SLOPE = 2.9;
	/** How much faster drops and snowflakes go then, in parts of their texture per tick. */
	private static final double STORM_RAIN_RUSH = 0.07;
	private static final double STORM_SNOW_RUSH = 0.16;

	private static double pivotY;
	private static double pivotYBefore;

	/** How far storms have carried the clouds beyond the way of calm wind. */
	private static double stormX;
	private static double stormZ;
	private static double stormXBefore;
	private static double stormZBefore;

	/** The same for gusts, when the wind is not that of ordinary weather. */
	private static double gustX;
	private static double gustZ;
	private static double gustXBefore;
	private static double gustZBefore;
	private static double rainRush;
	private static double snowRush;
	private static double extremeNow;

	private static Wind windNow = new Wind(1, 0, 0);
	private static Gusts gustsNow = WindField.gusts(0);

	private ClientWind() {
	}

	public static Wind at(ClientLevel level, float partialTick) {
		return SkyWind.at((double) level.getGameTime() + partialTick, level.getRainLevel(partialTick), level.getThunderLevel(partialTick), ClientSky.influence());
	}

	/** Sideways blocks per block of fall. Snow drifts gently in light wind and is swept along in a storm. */
	static double slope(boolean snow, double strength, double gust) {
		double slant = Settings.factor(snow ? Settings.SNOW_SLANT : Settings.RAIN_SLANT);
		double usual = snow ? Math.min(MAX_SNOW_SLOPE, strength * strength * gust) : Math.min(MAX_RAIN_SLOPE, strength * 0.5 * gust);
		// Gusts count for less here. Otherwise columns next to each other would point in very different directions.
		return slant * (usual + SkyWind.extreme(strength) * (snow ? STORM_SNOW_SLOPE : STORM_RAIN_SLOPE) * (0.8 + 0.2 * gust));
	}

	/** No slope is more than this. */
	static double steepest(double strength) {
		return Math.max(slope(true, strength, 1.5), slope(false, strength, 1.5));
	}

	/** The same for the wind of this moment. */
	static double extreme() {
		return extremeNow;
	}

	static double extreme(double strength) {
		return SkyWind.extreme(strength);
	}

	/** How far the wind has pushed the texture of rain or snow ahead. Only the part after the point matters. */
	static double rush(boolean snow, float partialTick) {
		return (snow ? snowRush : rainRush) + partialTick * extremeNow * (snow ? STORM_SNOW_RUSH : STORM_RAIN_RUSH);
	}

	/** The height at which slanted rain and snow are right above the place that they belong to. */
	static double pivot(float partialTick) {
		return Mth.lerp(partialTick, pivotYBefore, pivotY);
	}

	/** The gusts of this moment, which go with the wind also when a command has set it. */
	static Gusts gusts(long gameTime, float partialTick) {
		Gusts gusts = WindField.gusts((double) gameTime + partialTick);
		return new Gusts(gusts.travelledX() + Mth.lerp(partialTick, gustXBefore, gustX), gusts.travelledZ() + Mth.lerp(partialTick, gustZBefore, gustZ));
	}

	static double gust(double x, double z) {
		return gustsNow.at(x, z);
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
		ClientSky.tick(level);
		// Worked out once, because there can be thousands of particles that ask for it.
		windNow = at(level, 1);

		// The way of calm wind is known for all times. What the wind of this moment does differently has to be added up.
		Wind calm = WindField.at(level.getGameTime(), 0, 0);
		double calmSpeed = WindField.cloudSpeed(calm.strength());
		// The speed that a player has set is added up here too, so that clouds do not jump when it is changed.
		double speed = WindField.cloudSpeed(windNow.strength()) * Settings.factor(Settings.CLOUD_SPEED);
		stormXBefore = stormX;
		stormZBefore = stormZ;
		stormX += windNow.x() * speed - calm.x() * calmSpeed;
		stormZ += windNow.z() * speed - calm.z() * calmSpeed;

		double changed = ClientSky.changedWind();
		double gustSpeed = WindField.cloudSpeed(Math.min(0.55, windNow.strength()));
		gustXBefore = gustX;
		gustZBefore = gustZ;
		gustX += changed * (windNow.x() * gustSpeed - calm.x() * calmSpeed);
		gustZ += changed * (windNow.z() * gustSpeed - calm.z() * calmSpeed);
		gustsNow = gusts(level.getGameTime(), 1);

		rainRush = (rainRush + extremeNow * STORM_RAIN_RUSH) % 1;
		snowRush = (snowRush + extremeNow * STORM_SNOW_RUSH) % 1;
		extremeNow = extreme(windNow.strength());

		// Follows the camera slowly, so rain does not slide sideways each time the player jumps.
		pivotYBefore = pivotY;
		if (Math.abs(camera.y - pivotY) > 16) {
			pivotY = camera.y;
			pivotYBefore = pivotY;
		} else {
			pivotY += (camera.y - pivotY) * 0.05;
		}
	}
}
