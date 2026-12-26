package net.more.weather.sky;

/** What an amount of rain or snow from 0 to 1 means: how many drops fall and land, and how thick the fog is. See {@link Forecast#rain}. */
public final class Severity {
	private static final double DRIZZLE = 0.12;
	private static final double LIGHT_RAIN = 0.35;
	private static final double HEAVY_RAIN = 0.65;

	/** The end of the fog in blocks where it can only just be noticed. */
	private static final double FAINT_FOG = 700;

	private Severity() {
	}

	/** The part of the drops that fall, from 0 to 1. All of them do in heavy rain and in anything worse. */
	public static double falling(double severity) {
		if (severity < DRIZZLE) {
			return Math.max(0, severity) / DRIZZLE * 0.15;
		} else if (severity < LIGHT_RAIN) {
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
