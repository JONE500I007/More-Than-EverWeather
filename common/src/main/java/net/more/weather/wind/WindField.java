package net.more.weather.wind;

/**
 * The wind, worked out from the game time alone. Every player on a server sees the same wind and nothing has to be sent.
 *
 * <p>The wind is the speed of a point moving along a fixed looping path. Gusts are noise carried along that same path, so they
 * always travel with the wind and never jump when it turns, however old the world is.
 */
public final class WindField {
	/** Strength of each circular motion that makes up the path. */
	private static final double[] AMPLITUDE = {0.30, 0.15, 0.07};
	/** Radians per tick. The periods are about 30, 11 and 4 minutes; the negative one turns the other way. */
	private static final double[] FREQUENCY = {2 * Math.PI / 36000, -2 * Math.PI / 13100, 2 * Math.PI / 4700};
	private static final double[] PHASE = {0.7, 2.1, 4.4};

	/** How far gusts travel, in blocks per tick, at a calm-weather strength of 1. */
	private static final double GUST_SPEED = 1.3;
	public static final double GUST_SIZE = 28;
	/** The smaller gusts on top of the large ones: how much smaller, and where in the noise they are taken from. */
	public static final double SMALL_GUSTS = 2.7;
	public static final double SMALL_GUSTS_X = 31.4;
	public static final double SMALL_GUSTS_Z = 15.9;
	private static final double EDDY_SIZE = 6;
	private static final double EDDY_STRENGTH = 0.8;

	private WindField() {
	}

	/**
	 * @param time game time in ticks, with the partial tick added
	 * @param rain rain level, 0 to 1
	 * @param thunder thunder level, 0 to 1
	 */
	public static Wind at(double time, double rain, double thunder) {
		double x = 0;
		double z = 0;
		for (int i = 0; i < AMPLITUDE.length; i++) {
			double angle = FREQUENCY[i] * time + PHASE[i];
			x += AMPLITUDE[i] * Math.cos(angle);
			z += AMPLITUDE[i] * Math.sin(angle);
		}
		// The amplitudes keep this between 0.08 and 0.52, so there is always a direction.
		double calm = Math.sqrt(x * x + z * z);
		double strength = calm * (1 + 0.2 * rain) + 0.15 * rain + 0.3 * thunder;
		return new Wind(x / calm, z / calm, Math.min(1, strength));
	}

	/**
	 * How much faster than in calm weather the wind carries clouds, in blocks per tick before the drift of their height. Storms do not
	 * depend on the time alone, so this has to be added up while they last.
	 */
	public static double stormSpeed(Wind wind, double time) {
		double more = wind.strength() - at(time, 0, 0).strength();
		// Calm wind never reaches 0.55, so there is no jump when the rain starts.
		return GUST_SPEED * (Math.max(0, more) + 1.6 * Math.max(0, wind.strength() - 0.55));
	}

	/** How much a passing gust strengthens or weakens the wind at a position. See {@link Gusts#at}. */
	public static double gust(double time, double x, double z) {
		return gusts(time).at(x, z);
	}

	/** The gusts at one moment, for looking up many positions. */
	public static Gusts gusts(double time) {
		double pathX = 0;
		double pathZ = 0;
		for (int i = 0; i < AMPLITUDE.length; i++) {
			double angle = FREQUENCY[i] * time + PHASE[i];
			pathX += AMPLITUDE[i] / FREQUENCY[i] * Math.sin(angle);
			pathZ -= AMPLITUDE[i] / FREQUENCY[i] * Math.cos(angle);
		}
		return new Gusts(pathX * GUST_SPEED, pathZ * GUST_SPEED);
	}

	/** Smooth value noise between 0 and 1. */
	private static double noise(double x, double z) {
		long x0 = (long) Math.floor(x);
		long z0 = (long) Math.floor(z);
		double u = fade(x - x0);
		double v = fade(z - z0);
		double near = lerp(u, corner(x0, z0), corner(x0 + 1, z0));
		double far = lerp(u, corner(x0, z0 + 1), corner(x0 + 1, z0 + 1));
		return lerp(v, near, far);
	}

	/** Only uses 32 bits, so that sway.glsl can work out the same gusts on the graphics card. Change both together. */
	private static double corner(long x, long z) {
		int hash = (int) x * 0x9E3779B9 ^ (int) z * 0x85EBCA6B;
		hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
		hash = (hash ^ hash >>> 12) * 0x297A2D39;
		hash ^= hash >>> 15;
		return (hash >>> 8) / (double) (1 << 24);
	}

	private static double fade(double t) {
		return t * t * (3 - 2 * t);
	}

	private static double lerp(double t, double a, double b) {
		return a + t * (b - a);
	}

	/** A unit direction the wind blows towards, and a strength from 0 (still) to 1 (storm). */
	public record Wind(double x, double z, double strength) {
	}

	/** Gusts that have travelled this far along the wind's path. */
	public record Gusts(double travelledX, double travelledZ) {
		/** What to multiply the wind strength by: between 0.5 and 1.5. */
		public double at(double x, double z) {
			double u = (x - this.travelledX) / GUST_SIZE;
			double v = (z - this.travelledZ) / GUST_SIZE;
			return 0.5 + 0.7 * noise(u, v) + 0.3 * noise(u * SMALL_GUSTS + SMALL_GUSTS_X, v * SMALL_GUSTS + SMALL_GUSTS_Z);
		}

		/**
		 * The wind at a position with the gust there, bent by eddies.
		 *
		 * <p>The eddies are the curl of a noise field. Like real air, and unlike plain noise, that never piles up in one place
		 * or runs out in another. This gives the look of a fluid without solving the equations of one.
		 */
		public Wind local(Wind wind, double x, double z) {
			double u = (x - this.travelledX) / EDDY_SIZE;
			double v = (z - this.travelledZ) / EDDY_SIZE;
			double localX = wind.x() + EDDY_STRENGTH * (noise(u, v + 0.5) - noise(u, v - 0.5));
			double localZ = wind.z() - EDDY_STRENGTH * (noise(u + 0.5, v) - noise(u - 0.5, v));
			double speed = Math.max(0.1, Math.sqrt(localX * localX + localZ * localZ));
			return new Wind(localX / speed, localZ / speed, wind.strength() * Math.min(1.4, speed) * this.at(x, z));
		}
	}
}
