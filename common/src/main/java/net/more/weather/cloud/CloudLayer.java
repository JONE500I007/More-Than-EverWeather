package net.more.weather.cloud;

/** The layers of clouds, from the lowest to the highest. Distances are in blocks. */
public enum CloudLayer {
	/** Heaps with flat bottoms and high tops. They close up when it rains. */
	LOW(0, 12, 4, 16, 0.95, 0.07, 1, 0.56, 0.40, 0.27),
	/** Thin, broken sheets. */
	MIDDLE(48, 16, 2, 6, 0.6, 0.10, 1.6, 0.58, 0.47, 0.42),
	/** Faint streaks. */
	HIGH(112, 24, 1, 2, 0.38, 0.14, 4, 0.56, 0.52, 0.50);

	/** Above the height that the game gives to clouds. */
	public final int height;
	/** The width of a cell. Like in the game itself, clouds are made of square cells. */
	public final int cell;
	final int thinnest;
	final int thickest;
	/** How solid the densest parts are, from 0 to 1. */
	public final double solidity;
	/** Part of the speed of the gusts near the ground. */
	public final double drift;
	/** How much longer the clouds are from west to east than from north to south. */
	final double stretch;
	private final double clear;
	private final double rain;
	private final double thunder;

	CloudLayer(int height, int cell, int thinnest, int thickest, double solidity, double drift, double stretch, double clear, double rain, double thunder) {
		this.height = height;
		this.cell = cell;
		this.thinnest = thinnest;
		this.thickest = thickest;
		this.solidity = solidity;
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

	/** The thickness of a cell. In steps, so that the tops look built out of blocks. */
	public int thickness(double density) {
		int step = Math.max(1, (this.thickest - this.thinnest) / 6);
		return this.thinnest + (int) Math.round(density * (this.thickest - this.thinnest) / step) * step;
	}

	public int thickest() {
		return this.thickest;
	}
}
