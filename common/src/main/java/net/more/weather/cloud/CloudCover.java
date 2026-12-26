package net.more.weather.cloud;

/**
 * What the bands need to cover a part of the sky. They know three skies: that of a clear day, of rain and of a storm.
 *
 * @param amount part of the clouds of a clear day, below 1 when there are fewer
 */
public record CloudCover(double amount, double rain, double thunder) {
	/** About how much of the sky is covered by all bands together in the first two. */
	private static final double CLEAR = 0.42;
	private static final double RAIN = 0.89;

	/** @param covered from 0 to 1 */
	public static CloudCover of(double covered) {
		return new CloudCover(Math.min(1, covered / CLEAR), Math.clamp((covered - CLEAR) / (RAIN - CLEAR), 0, 1), Math.clamp((covered - RAIN) / (1 - RAIN), 0, 1));
	}
}
