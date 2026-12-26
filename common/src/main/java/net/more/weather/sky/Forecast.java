package net.more.weather.sky;

/**
 * How much rain, wind and clouds there are, each from 0 to 1. They do not depend on each other, so there can be a drizzle in a strong
 * wind or a downpour in calm air. The server draws them from its {@link Climate}, and here they only go up and down a little.
 *
 * <p>On a server without the mod nothing is drawn. Then they come from the game time alone, so that all players still see the same, and
 * the weather of the game decides the range of each.
 */
public final class Forecast {
	private static final int RAIN = 1;
	private static final int WIND = 2;
	private static final int CLOUDS = 3;
	/** Ticks in which one of them can become something completely different. */
	private static final double PERIOD = 7000;
	/** Only storms have a stronger wind, in which rain and snow fly sideways. */
	static final double ORDINARY_WIND = 0.88;
	static final double STORM_WIND = 0.98;

	private Forecast() {
	}

	/** How heavy the rain or snow is where some falls. It does not tell whether it does. @param thunder from 0 to 1 */
	public static double rain(double time, double thunder, Influence influence) {
		double chance = chance(RAIN, time);
		double amount = influence.draw().rain() >= 0 ? around(influence.draw().rain(), chance) : lerp(thunder, lerp(chance, 0.05, 0.75), lerp(chance, 0.6, 0.95));
		amount = lerp(influence.storm(), lerp(influence.drizzle(), amount, 0.08), 1);
		return influence.rain().over(amount);
	}

	/** @param rain the rain level of the game, like thunder from 0 to 1 */
	public static double wind(double time, double rain, double thunder, Influence influence) {
		double chance = chance(WIND, time);
		double amount;
		if (influence.draw().wind() >= 0) {
			amount = around(influence.draw().wind(), chance);
		} else {
			// Most clear days are calm.
			amount = lerp(rain, lerp(Math.pow(chance, 1.6), 0.04, 0.65), lerp(chance, 0.08, 0.85));
			amount = lerp(thunder, amount, lerp(chance, 0.45, ORDINARY_WIND));
		}
		amount = lerp(influence.storm(), amount * (1 - 0.4 * influence.drizzle()), STORM_WIND);
		return influence.wind().over(amount);
	}

	/** The part of the sky that is covered. */
	public static double clouds(double time, double rain, double thunder, Influence influence) {
		double chance = chance(CLOUDS, time);
		double amount;
		if (influence.draw().clouds() >= 0) {
			amount = around(influence.draw().clouds(), chance);
		} else {
			amount = lerp(thunder, lerp(rain, lerp(chance, 0.05, 0.65), lerp(chance, 0.72, 0.92)), lerp(chance, 0.95, 1));
		}
		amount = lerp(influence.drizzle(), amount, 0.68);
		amount = lerp(influence.overcast(), lerp(influence.cloudy(), amount, 0.75), 0.97);
		return influence.clouds().over(lerp(influence.storm(), amount, 1));
	}

	/** What was drawn, a little up or down. */
	private static double around(double drawn, double chance) {
		return Math.clamp(drawn + 0.08 * (chance - 0.5), 0, 1);
	}

	/** Smooth noise that uses the whole range from 0 to 1, different for each kind. */
	static double chance(int kind, double time) {
		double noise = 0.75 * noise(kind, time / PERIOD) + 0.25 * noise(kind + 10, time / PERIOD * 2.7);
		return Math.clamp((noise - 0.5) * 1.7 + 0.5, 0, 1);
	}

	private static double noise(int kind, double place) {
		long cell = (long) Math.floor(place);
		double t = place - cell;
		return lerp(t * t * (3 - 2 * t), corner(kind, cell), corner(kind, cell + 1));
	}

	private static double corner(int kind, long cell) {
		int hash = (int) cell * 0x9E3779B9 ^ kind * 0x85EBCA6B;
		hash = (hash ^ hash >>> 15) * 0x2C1B3C6D;
		hash = (hash ^ hash >>> 12) * 0x297A2D39;
		hash ^= hash >>> 15;
		return (hash >>> 8) / (double) (1 << 24);
	}

	static double lerp(double t, double from, double to) {
		return from + t * (to - from);
	}
}
