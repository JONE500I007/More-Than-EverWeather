package net.more.weather.cloud;

/**
 * Where the clouds are. Like the wind, this only depends on the time and the weather, so all players on a server see the same sky.
 *
 * <p>Positions are those in the pattern of a layer, which drifts with the wind as a whole. While it drifts, the clouds slowly grow
 * and shrink.
 */
public final class CloudField {
	/** Ticks in which the shape of a cloud changes completely. */
	private static final double LIFETIME = 4800;
	/** Between the edge of a cloud and its densest part, in noise. */
	private static final double SOFTNESS = 0.17;

	private CloudField() {
	}

	/** How dense the clouds are in a cell: 0 for clear sky, and up to 1. */
	public static double density(CloudLayer layer, int cellX, int cellZ, double time, double rain, double thunder) {
		double x = (cellX + 0.5) * layer.spacing / layer.stretch;
		double z = (cellZ + 0.5) * layer.spacing;
		double t = time / LIFETIME;
		int seed = layer.ordinal() * 7919;
		double shape = 0.5 * noise(seed, x / 170, z / 170, t * 0.6) + 0.32 * noise(seed + 1, x / 72, z / 72, t) + 0.18 * noise(seed + 2, x / 30, z / 30, t * 1.7);
		// Some regions have more clouds than others.
		double region = 0.24 * (noise(seed + 3, x / 1100, z / 1100, t * 0.3) - 0.5);
		return Math.clamp((shape + region - layer.threshold(rain, thunder)) / SOFTNESS, 0, 1);
	}

	/** Smooth value noise between 0 and 1. */
	private static double noise(int seed, double x, double y, double z) {
		int x0 = (int) Math.floor(x);
		int y0 = (int) Math.floor(y);
		int z0 = (int) Math.floor(z);
		double u = fade(x - x0);
		double v = fade(y - y0);
		double w = fade(z - z0);
		return lerp(w, slice(seed, x0, y0, z0, u, v), slice(seed, x0, y0, z0 + 1, u, v));
	}

	private static double slice(int seed, int x, int y, int z, double u, double v) {
		return lerp(v, lerp(u, corner(seed, x, y, z), corner(seed, x + 1, y, z)), lerp(u, corner(seed, x, y + 1, z), corner(seed, x + 1, y + 1, z)));
	}

	private static double corner(int seed, int x, int y, int z) {
		int hash = x * 0x9E3779B9 ^ y * 0x85EBCA6B ^ z * 0xC2B2AE35 ^ seed * 0x27D4EB2F;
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
}
