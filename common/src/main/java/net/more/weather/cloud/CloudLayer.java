package net.more.weather.cloud;

/** The layers of clouds, from the lowest to the highest. Distances are in blocks. */
public enum CloudLayer {
	/** Heaps of boxes. They close up when it rains. */
	LOW(0, 28, 42, 15, 4, 0.24, 0.42, 0.07, 1, 0.56, 0.40, 0.27),
	/** Thin, broken sheets. */
	MIDDLE(80, 40, 62, 8, 2, 0.17, 0.27, 0.10, 1.6, 0.58, 0.47, 0.42),
	/** Faint streaks. */
	HIGH(150, 60, 88, 4, 1, 0.14, 0.18, 0.14, 3, 0.56, 0.52, 0.50);

	/** Above the height that the game gives to clouds. */
	public final int height;
	/** Between the middles of two boxes, before they are moved about. */
	public final int spacing;
	/** Of an average box. Wider than the spacing, so that boxes overlap. */
	final double width;
	final double boxHeight;
	/** The number of boxes on top of each other in the densest clouds. A storm adds one. */
	final int stack;
	/** How solid one box is, from 0 to 1. Clouds look solid where many boxes overlap. */
	private final double opacity;
	private final double stormOpacity;
	/** Part of the speed of the gusts near the ground. */
	public final double drift;
	/** How much longer the clouds are from west to east than from north to south. */
	final double stretch;
	private final double clear;
	private final double rain;
	private final double thunder;

	CloudLayer(int height, int spacing, double width, double boxHeight, int stack, double opacity, double stormOpacity, double drift, double stretch, double clear, double rain,
			double thunder) {
		this.height = height;
		this.spacing = spacing;
		this.width = width;
		this.boxHeight = boxHeight;
		this.stack = stack;
		this.opacity = opacity;
		this.stormOpacity = stormOpacity;
		this.drift = drift;
		this.stretch = stretch;
		this.clear = clear;
		this.rain = rain;
		this.thunder = thunder;
	}

	/** There is a cloud wherever the noise is above this. */
	double threshold(double rainLevel, double thunderLevel) {
		double wet = this.clear + (this.rain - this.clear) * rainLevel;
		return wet + (this.thunder - this.rain) * thunderLevel;
	}

	double opacity(double rainLevel, double thunderLevel) {
		return this.opacity + (this.stormOpacity - this.opacity) * (0.4 * rainLevel + 0.6 * thunderLevel);
	}

	/** The height of the tallest clouds. */
	public double thickest() {
		return (this.stack + 1.5) * this.boxHeight;
	}
}
