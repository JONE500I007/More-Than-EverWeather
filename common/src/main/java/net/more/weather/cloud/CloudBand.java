package net.more.weather.cloud;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The clouds between two heights. The bands touch each other, and in each of them clouds are at any height, so together they fill
 * the sky from {@link #LOWEST} to {@link #HIGHEST} without a gap. They only exist because clouds drift faster higher up.
 *
 * <p>Heights are in blocks above the height that the game gives to clouds, which is 192 in the overworld. Most clouds are there.
 */
public final class CloudBand {
	public static final double LOWEST = -92;
	public static final double HIGHEST = 150;

	/** How much of the sky each band covers when it is clear, in rain and in a storm. The fourth one is at the height of the game. */
	private static final double[][] COVER = {
			{0.012, 0.02, 0.03},
			{0.02, 0.05, 0.08},
			{0.07, 0.18, 0.30},
			{0.27, 0.74, 0.97},
			{0.11, 0.30, 0.50},
			{0.08, 0.20, 0.34},
			{0.065, 0.15, 0.25},
			{0.055, 0.12, 0.18},
			{0.05, 0.09, 0.13}
	};

	/** From the lowest to the highest. */
	public static final List<CloudBand> ALL = IntStream.range(0, COVER.length).mapToObj(CloudBand::new).toList();

	public final int index;
	/** The lowest and highest place for the bottom of a cloud. */
	public final double bottom;
	public final double top;
	/** Between the middles of two boxes, before they are moved about. */
	public final int spacing;
	/** Of an average box. Wider than the spacing, so that boxes overlap. */
	final double width;
	final double boxHeight;
	/** The number of boxes on top of each other in the densest clouds. A storm adds one. */
	final int stack;
	/** How solid one box is, from 0 to 1. Clouds look solid where many boxes overlap. */
	private final double opacity;
	/** Part of the speed of the wind near the ground. */
	public final double drift;
	/** How much longer the clouds are from west to east than from north to south. */
	final double stretch;

	private CloudBand(int index) {
		this.index = index;
		double thickness = (HIGHEST - LOWEST) / COVER.length;
		this.bottom = LOWEST + index * thickness;
		this.top = this.bottom + thickness;
		double middle = (this.bottom + this.top) / 2;
		// From 0 where most clouds are to 1 for the highest and the lowest ones.
		double above = Math.clamp(middle / HIGHEST, 0, 1);
		double below = Math.clamp(middle / LOWEST, 0, 1);

		// Thinner, wider and fainter the higher they are, until only streaks are left. Low clouds are large, but faint as well.
		this.spacing = (int) Math.round(28 + 8 * above - 4 * below);
		this.width = 42 + 20 * above;
		this.boxHeight = 15 - 11 * above - 3 * below;
		this.stack = (int) Math.round(4 - 2.4 * above);
		this.opacity = 0.24 - 0.13 * above - 0.08 * below;
		this.drift = 0.05 + 0.09 * (middle - LOWEST) / (HIGHEST - LOWEST);
		this.stretch = 1 + 2.2 * above;
	}

	/** The part of the sky that this band covers. */
	public double cover(double rainLevel, double thunderLevel) {
		double[] cover = COVER[this.index];
		double wet = cover[0] + (cover[1] - cover[0]) * rainLevel;
		return wet + (cover[2] - cover[1]) * thunderLevel;
	}

	double opacity(double rainLevel, double thunderLevel) {
		return this.opacity * (1 + 0.3 * rainLevel + 0.45 * thunderLevel);
	}

	/** The height of the tallest clouds. */
	public double thickest() {
		return (this.stack + 1.5) * this.boxHeight;
	}

	@Override
	public String toString() {
		return String.format(java.util.Locale.ROOT, "clouds at Y %.0f to %.0f", 192 + this.bottom, 192 + this.top);
	}
}
