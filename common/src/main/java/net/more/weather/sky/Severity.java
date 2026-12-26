package net.more.weather.sky;

/**
 * How bad the weather is, as one number for everything that has to go together: how many drops fall and land, and how thick the
 * fog is. Rain is not always equally heavy. It gets lighter and heavier over some minutes, for all players at the same time.
 */
public final class Severity {
	private static final double DRIZZLE = 0.12;
	private static final double LIGHT_RAIN = 0.35;
	private static final double HEAVY_RAIN = 0.65;
	private static final double THUNDER = 0.75;
	private static final double HEAVY_THUNDER = 0.85;

	/** The end of the fog in blocks where it can only just be noticed. */
	private static final double FAINT_FOG = 700;

	private Severity() {
	}

	/**
	 * From 0 to 1 for the kind of weather, no matter how far it has started. A storm is 1.
	 *
	 * @param time in ticks
	 * @param thunder like the others from 0 to 1
	 * @param storm how much of a storm it is, by its kind or by its wind
	 */
	public static double at(double time, double thunder, double drizzle, double storm) {
		double wave = 0.5 + 0.3 * Math.sin(time * 2 * Math.PI / 7000) + 0.2 * Math.sin(time * 2 * Math.PI / 2900 + 1);
		double severity = lerp(thunder, lerp(wave, LIGHT_RAIN, HEAVY_RAIN), lerp(wave, THUNDER, HEAVY_THUNDER));
		return lerp(storm, lerp(drizzle, severity, DRIZZLE), 1);
	}

	/** The part of the drops that fall, from 0 to 1. All of them do in heavy rain and in anything worse. */
	public static double falling(double severity) {
		if (severity < LIGHT_RAIN) {
			return lerp(Math.clamp((severity - DRIZZLE) / (LIGHT_RAIN - DRIZZLE), 0, 1), 0.15, 0.6);
		}
		return lerp(Math.clamp((severity - LIGHT_RAIN) / (HEAVY_RAIN - LIGHT_RAIN), 0, 1), 0.6, 1);
	}

	/** The same for those that land, of which there can be more than usual: up to {@code most} times as many in a storm. */
	public static double landing(double severity, double most) {
		return falling(severity) * lerp(Math.clamp((severity - HEAVY_RAIN) / (1 - HEAVY_RAIN), 0, 1), 1, most);
	}

	/** How far one can see at all, in blocks. @param nearest the same in a storm */
	public static double fogEnd(double severity, double nearest) {
		return nearest * Math.pow(FAINT_FOG / nearest, 1 - Math.pow(severity, 1.6));
	}

	private static double lerp(double t, double from, double to) {
		return from + t * (to - from);
	}
}
