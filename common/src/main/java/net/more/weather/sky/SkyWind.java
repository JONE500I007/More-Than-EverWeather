package net.more.weather.sky;

import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Wind;

/** The wind with the strength of the forecast, and with what a command has set. Used by the server to tell it, and by clients to show it. */
public final class SkyWind {
	/** Stands for something that nobody has set. */
	public static final float AUTO = -1;
	/** In blocks per second. Only a measure for people: a strength of 1 is this much. */
	public static final double STRONGEST = 30;

	private SkyWind() {
	}

	/** @param rain rain level of the game, like thunder from 0 to 1 */
	public static Wind at(double time, double rain, double thunder, Influence influence) {
		Wind wind = WindField.at(time, 0, 0);
		double strength = Forecast.wind(time, rain, thunder, influence);
		double set = influence.direction().set();
		if (set <= 0) {
			return new Wind(wind.x(), wind.z(), strength);
		}
		double angle = Math.toDegrees(Math.atan2(wind.z(), wind.x()));
		double turned = Math.toRadians(angle + Math.IEEEremainder(influence.direction().value() - angle, 360) * set);
		return new Wind(Math.cos(turned), Math.sin(turned), strength);
	}

	/** From 0 in ordinary wind to 1 in the strongest: how much rain and snow fly sideways. */
	public static double extreme(double strength) {
		double t = Math.clamp((strength - Forecast.ORDINARY_WIND) / (Forecast.STORM_WIND - Forecast.ORDINARY_WIND), 0, 1);
		return t * t * (3 - 2 * t);
	}
}
