package net.more.weather.cloud;

/**
 * Builds clouds out of large see-through boxes that overlap. One box can hardly be seen and many look solid, so clouds are thick in
 * the middle and fade out at their edges. Positions are in blocks from the corner of a cell, at the height of the band.
 */
public final class CloudBoxes {
	private static final double FARTHEST = 2048;
	/** How much darker the bottom of a cloud is than its top. */
	private static final double SHADOW = 0.2;

	private CloudBoxes() {
	}

	public interface Output {
		/**
		 * @param x the middle of the box, like z
		 * @param y the bottom of the box
		 * @param alpha from 0 to 1
		 */
		void box(double x, double y, double z, double width, double height, double depth, double brightness, double alpha);
	}

	public static void build(CloudBand band, int centerX, int centerZ, int radius, double time, double rain, double thunder, boolean below, boolean flat, Output output) {
		build(band, CloudLook.USUAL, centerX, centerZ, radius, time, rain, thunder, below, flat, output);
	}

	/**
	 * @param below whether the camera is below the band
	 * @param flat whether to use as few boxes as possible
	 */
	public static void build(CloudBand band, CloudLook look, int centerX, int centerZ, int radius, double time, double rain, double thunder, boolean below, boolean flat, Output output) {
		if (look.amount() <= 0) {
			return;
		}
		double threshold = CloudField.threshold(band.cover(rain, thunder) * look.amount());
		// From far to near, because everything behind a box has to be there already when it is drawn.
		for (int ring = 2 * radius; ring >= 0; ring--) {
			for (int x = -Math.min(ring, radius); x <= Math.min(ring, radius); x++) {
				int z = ring - Math.abs(x);
				if (z <= radius && x * x + z * z <= radius * radius) {
					cell(band, look, centerX, centerZ, x, z, threshold, time, rain, thunder, below, flat, output);
					if (z != 0) {
						cell(band, look, centerX, centerZ, x, -z, threshold, time, rain, thunder, below, flat, output);
					}
				}
			}
		}
	}

	private static void cell(CloudBand band, CloudLook look, int centerX, int centerZ, int x, int z, double threshold, double time, double rain, double thunder, boolean below, boolean flat, Output output) {
		double density = CloudField.density(band, centerX + x, centerZ + z, time, threshold);
		if (density <= 0) {
			return;
		}
		double distance = Math.sqrt((double) x * x + (double) z * z) * band.spacing;
		double share = 1 - (1 - look.left()) * Math.clamp((distance - look.detailed()) / (FARTHEST - look.detailed()), 0, 1);
		double bottom = CloudField.height(band, centerX + x, centerZ + z, time);
		double opacity = band.opacity(rain, thunder) * look.opacity();
		double boxHeight = band.boxHeight * look.thickness();
		int stack = flat ? 1 : band.stack + (thunder > 0 ? 1 : 0);
		// The last box is only there in a storm.
		double boxes = flat ? 2 * density : density * (band.stack + thunder);

		for (int i = 0; i < stack; i++) {
			// The farthest box first here as well.
			int level = below ? stack - 1 - i : i;
			int seed = hash(centerX + x, centerZ + z, band.index * 16 + level);
			// Boxes come and go by fading, never at once.
			double here = Math.min(1, boxes - level) * Math.clamp((share - random(seed, 0)) * 8 + 1, 0, 1);
			if (here <= 0.02) {
				continue;
			}
			// Higher boxes are smaller, which makes heaps, and those that stand for others are larger.
			double size = band.width * (0.75 + 0.5 * random(seed, 1)) * (1 - 0.35 * level / band.stack) / Math.sqrt(share);
			double height = boxHeight * (0.8 + 0.5 * random(seed, 2));
			double boxX = (x + 0.5 + 0.7 * (random(seed, 3) - 0.5)) * band.spacing;
			double boxZ = (z + 0.5 + 0.7 * (random(seed, 4) - 0.5)) * band.spacing;
			// The height is that of the middle of a cloud, but nothing goes below the lowest one.
			double boxY = Math.max(CloudBand.LOWEST - band.bottom, bottom + boxHeight * (level * 0.75 + 0.35 * random(seed, 5) - 0.3 * band.stack));
			double light = 1 - SHADOW * (1 - (level + 0.5) / stack) * density;
			output.box(boxX, boxY, boxZ, size * Math.sqrt(band.stretch), height, size, light, Math.min(1, opacity * here));
		}
	}

	private static int hash(int x, int z, int seed) {
		int hash = x * 0x9E3779B9 ^ z * 0x85EBCA6B ^ seed * 0x27D4EB2F;
		hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
		return (hash ^ hash >>> 12) * 0x297A2D39;
	}

	/** One of several numbers between 0 and 1 for each box. */
	private static double random(int seed, int index) {
		int hash = (seed + index * 0x9E3779B9) * 0x2C1B3C6D;
		hash = (hash ^ hash >>> 13) * 0x297A2D39;
		hash ^= hash >>> 15;
		return (hash >>> 8) / (double) (1 << 24);
	}
}
