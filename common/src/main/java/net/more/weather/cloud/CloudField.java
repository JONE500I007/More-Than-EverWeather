package net.more.weather.cloud;

import java.util.Arrays;

/**
 * Where the clouds are. Like the wind, this only depends on the time and the weather, so all players on a server see the same sky.
 *
 * <p>Positions are those in the pattern of a band, which drifts with the wind as a whole. While it drifts, the clouds slowly grow
 * and shrink.
 */
public final class CloudField {
	/** Ticks in which the shape of a cloud changes completely. */
	private static final double LIFETIME = 4800;
	/** Between the edge of a cloud and its densest part, in noise, where there are many clouds. */
	private static final double SOFTNESS = 0.17;
	/** The noise at many places, in order. Tells which part of the sky is above a value. */
	private static final double[] SORTED = sample();

	private CloudField() {
	}

	/** How dense the clouds are in a cell: 0 for clear sky, and up to 1. */
	public static double density(CloudBand band, int cellX, int cellZ, double time, double threshold) {
		double x = (cellX + 0.5) * band.spacing / band.stretch;
		double z = (cellZ + 0.5) * band.spacing;
		return Math.clamp((shape(band.index * 7919, x, z, time / LIFETIME) - threshold) / softness(band), 0, 1);
	}

	/** Where clouds are rare, only the peaks of the noise are left of them. This makes whole clouds out of those and not only faint edges. */
	private static double softness(CloudBand band) {
		return SOFTNESS * (0.3 + 0.7 * Math.min(1, band.cover(0, 0) / 0.3));
	}

	/** There is a cloud wherever the noise is above this. */
	public static double threshold(CloudBand band, double rain, double thunder) {
		return threshold(band.cover(rain, thunder));
	}

	/** @param cover the part of the sky to cover. More than all of it is the same as all of it. */
	static double threshold(double cover) {
		double place = (1 - Math.clamp(cover, 0, 1)) * (SORTED.length - 1);
		int index = (int) place;
		return lerp(place - index, SORTED[index], SORTED[Math.min(index + 1, SORTED.length - 1)]);
	}

	/**
	 * The height of the clouds at a place, from the bottom of their band. It changes so slowly from place to place that a cloud stays
	 * in one piece, while the next one can be anywhere.
	 */
	public static double height(CloudBand band, int cellX, int cellZ, double time) {
		double x = (cellX + 0.5) * band.spacing / 420;
		double z = (cellZ + 0.5) * band.spacing / 420;
		// Noise is mostly close to 0.5, so it is spread out to use the whole band.
		double spread = (noise(band.index * 7919 + 4, x, z, time / LIFETIME * 0.2) - 0.5) * 1.7 + 0.5;
		return Math.clamp(spread, 0, 1) * (band.top - band.bottom);
	}

	private static double shape(int seed, double x, double z, double t) {
		double shape = 0.5 * noise(seed, x / 170, z / 170, t * 0.6) + 0.32 * noise(seed + 1, x / 72, z / 72, t) + 0.18 * noise(seed + 2, x / 30, z / 30, t * 1.7);
		// Some regions have more clouds than others.
		double region = 0.24 * (noise(seed + 3, x / 1100, z / 1100, t * 0.3) - 0.5);
		return shape + region;
	}

	private static double[] sample() {
		double[] values = new double[40000];
		for (int i = 0; i < values.length; i++) {
			// Far apart, so that there are clouds of every size among them.
			values[i] = shape(-1, i % 200 * 331.7, i / 200 * 287.3, i % 7 * 13.37);
		}
		Arrays.sort(values);
		return values;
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
