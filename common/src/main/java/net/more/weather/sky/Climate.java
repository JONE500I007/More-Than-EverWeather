package net.more.weather.sky;

import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * How rare each kind of rain, wind and sky is. The three are drawn on their own, so any of them can come together, only that rain
 * always has enough clouds above it.
 *
 * @param stormChance the part of thunderstorms that become the worst kind of storm
 * @param rainAfterSleep how often it rains when players wake up
 * @param shortest minutes until the next change
 * @param longest the same at most
 */
public record Climate(List<Level> wind, List<Level> clouds, List<Level> rain, double stormChance, double rainAfterSleep, double shortest, double longest) {
	/** Amounts from 0 to 1 that come up with this weight. Only the weights next to each other count, they do not need to add up to 100. */
	public record Level(String name, double from, double to, double weight) {
		Level withWeight(double weight) {
			return new Level(this.name, this.from, this.to, weight);
		}
	}

	/** Amounts of rain, wind and clouds from 0 to 1, or -1 where nothing has been drawn. */
	public record Draw(float rain, float wind, float clouds) {
		public static final Draw NONE = new Draw(-1, -1, -1);
	}

	public static final Climate USUAL = new Climate(
			List.of(new Level("calm", 0, 0.2, 45), new Level("moderate", 0.2, 0.5, 35), new Level("strong", 0.5, 0.8, 16), new Level("gale", 0.8, 1, 4)),
			List.of(new Level("clear", 0, 0.2, 30), new Level("partly", 0.2, 0.6, 45), new Level("cloudy", 0.6, 0.85, 17), new Level("overcast", 0.85, 1, 8)),
			List.of(new Level("drizzle", 0.03, 0.15, 30), new Level("light", 0.15, 0.4, 35), new Level("moderate", 0.4, 0.6, 25), new Level("heavy", 0.6, 1, 10)),
			0.2, 0.16, 10, 20);

	/** @param random numbers from 0 to 1 */
	public Draw draw(boolean raining, boolean thundering, DoubleSupplier random) {
		if (raining && thundering) {
			return new Draw((float) between(0.6, 0.95, random), (float) between(0.45, Forecast.ORDINARY_WIND, random), (float) between(0.95, 1, random));
		}
		float wind = (float) pick(this.wind, random);
		if (raining) {
			double rain = pick(this.rain, random);
			// More rain comes from a darker sky.
			return new Draw((float) rain, wind, (float) Math.min(1, between(0.66, 0.78, random) + 0.22 * rain));
		}
		// How much it will rain is drawn again when it starts.
		return new Draw((float) pick(this.rain, random), wind, (float) pick(this.clouds, random));
	}

	/** Ticks until the next change. */
	public long wait(DoubleSupplier random) {
		return Math.max(20, Math.round(between(this.shortest, this.longest, random) * 60 * 20));
	}

	private static double pick(List<Level> levels, DoubleSupplier random) {
		double place = random.getAsDouble() * levels.stream().mapToDouble(Level::weight).sum();
		Level picked = levels.getFirst();
		for (Level level : levels) {
			if (level.weight() > 0) {
				picked = level;
				if (place < level.weight()) {
					break;
				}
			}
			place -= level.weight();
		}
		return between(picked.from(), picked.to(), random);
	}

	private static double between(double from, double to, DoubleSupplier random) {
		return from + random.getAsDouble() * (to - from);
	}
}
