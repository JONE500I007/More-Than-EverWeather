package net.more.weather.cloud;

/**
 * What a player has set for the clouds.
 *
 * @param amount part of the usual clouds
 * @param thickness part of the usual height of a cloud
 * @param opacity part of the usual opacity
 * @param detail from 0 for the fewest boxes to 3 for the most
 */
public record CloudLook(double amount, double thickness, double opacity, int detail) {
	public static final CloudLook USUAL = new CloudLook(1, 1, 1, 2);

	private static final double[] DETAILED = {200, 300, 450, 1000};
	private static final double[] LEFT = {0.12, 0.2, 0.3, 0.6};

	/** Up to here every box is drawn. Farther away there are fewer and larger ones, or there would be far too many. */
	double detailed() {
		return DETAILED[this.detail];
	}

	/** The part of the boxes that is left at the farthest distance. */
	double left() {
		return LEFT[this.detail];
	}
}
