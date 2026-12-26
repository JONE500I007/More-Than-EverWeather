package net.more.weather.sky;

import net.more.weather.wind.WindField;
import net.more.weather.wind.WindField.Wind;

/** What special weather and the command make out of the wind. Used by the server to tell the wind, and by clients to show it. */
public final class SkyWind {
	/** Stands for a wind that nobody has set. */
	public static final float AUTO = -1;
	/** In blocks per second. Only a measure for people: a strength of 1 is this much. */
	public static final double STRONGEST = 30;
	/** Ordinary weather stays below this. Above it, rain and snow start to fly sideways. */
	private static final double ORDINARY = 0.88;
	private static final double STORM = 0.98;

	private SkyWind() {
	}

	/** From 0 to 1, how much each thing counts at the moment. The strength and direction are those that the command has set. */
	public record Influence(double drizzle, double storm, double strengthSet, double strength, double directionSet, double direction) {
		public static final Influence NONE = new Influence(0, 0, 0, 0, 0, 0);
	}

	/** @param rain rain level of the game, like thunder from 0 to 1 */
	public static Wind at(double time, double rain, double thunder, Influence influence) {
		// A drizzle comes with a light breeze.
		Wind wind = WindField.at(time, rain * (1 - 0.8 * influence.drizzle), thunder);
		double strength = lerp(influence.storm, Math.min(ORDINARY, wind.strength()), STORM);
		strength = lerp(influence.strengthSet, strength, influence.strength);
		if (influence.directionSet <= 0) {
			return new Wind(wind.x(), wind.z(), strength);
		}
		double angle = Math.toDegrees(Math.atan2(wind.z(), wind.x()));
		double turned = Math.toRadians(angle + Math.IEEEremainder(influence.direction - angle, 360) * influence.directionSet);
		return new Wind(Math.cos(turned), Math.sin(turned), strength);
	}

	/** From 0 in ordinary wind to 1 in the strongest: how much rain and snow fly sideways. */
	public static double extreme(double strength) {
		double t = Math.clamp((strength - ORDINARY) / (STORM - ORDINARY), 0, 1);
		return t * t * (3 - 2 * t);
	}

	private static double lerp(double t, double from, double to) {
		return from + t * (to - from);
	}
}
