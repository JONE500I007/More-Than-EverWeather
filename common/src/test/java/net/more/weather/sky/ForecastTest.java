package net.more.weather.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.more.weather.cloud.CloudCover;
import net.more.weather.sky.Climate.Draw;
import net.more.weather.sky.Influence.Dial;

class ForecastTest {
	private static final int DAYS = 200;
	private static final Influence DRIZZLE = new Influence(Draw.NONE, 1, 0, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);
	private static final Influence STORM = new Influence(Draw.NONE, 0, 1, 0, 0, Dial.AUTO, Dial.AUTO, Dial.AUTO, Dial.AUTO);

	@Test
	void eachOfThemUsesItsWholeRangeOnItsOwn() {
		boolean lightRainStrongWind = false;
		boolean heavyRainLittleWind = false;
		double[] sum = new double[3];
		double[] square = new double[3];
		double[] cross = new double[3];
		int count = 0;
		double least = 1;
		double most = 0;
		for (int time = 0; time < DAYS * 24000; time += 200) {
			double rain = Forecast.rain(time, 0, Influence.NONE);
			double wind = Forecast.wind(time, 1, 0, Influence.NONE);
			lightRainStrongWind |= rain < 0.12 && wind > 0.75;
			heavyRainLittleWind |= rain > 0.7 && wind < 0.15;
			least = Math.min(least, rain);
			most = Math.max(most, rain);
			for (int i = 0; i < 3; i++) {
				double value = Forecast.chance(i + 1, time);
				sum[i] += value;
				square[i] += value * value;
				cross[i] += value * Forecast.chance((i + 1) % 3 + 1, time);
			}
			count++;
		}
		assertTrue(lightRainStrongWind && heavyRainLittleWind);
		assertTrue(least < 0.06 && most > 0.74, least + " to " + most);
		for (int i = 0; i < 3; i++) {
			int other = (i + 1) % 3;
			double related = (cross[i] / count - sum[i] * sum[other] / count / count)
					/ Math.sqrt((square[i] / count - Math.pow(sum[i] / count, 2)) * (square[other] / count - Math.pow(sum[other] / count, 2)));
			assertTrue(Math.abs(related) < 0.15, "they should not depend on each other, but " + related);
			assertEquals(0.5, sum[i] / count, 0.06);
		}
	}

	@Test
	void nothingJumps() {
		for (int time = 0; time < 400000; time++) {
			assertEquals(Forecast.rain(time, 0, Influence.NONE), Forecast.rain(time + 1, 0, Influence.NONE), 0.001);
			assertEquals(Forecast.wind(time, 1, 0, Influence.NONE), Forecast.wind(time + 1, 1, 0, Influence.NONE), 0.001);
			assertEquals(Forecast.clouds(time, 0, 0, Influence.NONE), Forecast.clouds(time + 1, 0, 0, Influence.NONE), 0.001);
		}
	}

	@Test
	void theWeatherOfTheGameDecidesTheRange() {
		for (int time = 0; time < 1000000; time += 500) {
			assertTrue(Forecast.rain(time, 1, Influence.NONE) >= 0.6 && Forecast.rain(time, 1, Influence.NONE) <= 0.95);
			assertEquals(1, Forecast.rain(time, 1, STORM), 1e-9);
			assertEquals(0.08, Forecast.rain(time, 0, DRIZZLE), 1e-9);
			assertTrue(Forecast.clouds(time, 0, 0, Influence.NONE) < Forecast.clouds(time, 1, 0, Influence.NONE));
			assertTrue(Forecast.clouds(time, 1, 1, Influence.NONE) >= 0.95);
			assertTrue(Forecast.wind(time, 0, 0, Influence.NONE) <= 0.65);
		}
	}

	@Test
	void commandsSetEachOfThem() {
		Influence set = new Influence(Draw.NONE, 0, 1, 0, 0, Dial.of(0.1F), Dial.of(0.75F), Dial.of(0.3F), Dial.AUTO);
		assertEquals(0.1, Forecast.rain(5000, 1, set), 1e-6);
		assertEquals(0.75, Forecast.wind(5000, 1, 1, set), 1e-6);
		assertEquals(0.3, Forecast.clouds(5000, 1, 1, set), 1e-6);
	}

	@Test
	void moreCloudsCoverMore() {
		CloudCover none = CloudCover.of(0);
		assertEquals(new CloudCover(0, 0, 0), none);
		assertEquals(1, CloudCover.of(1).thunder(), 1e-9);
		CloudCover before = none;
		for (int i = 1; i <= 100; i++) {
			CloudCover cover = CloudCover.of(i / 100.0);
			assertTrue(cover.amount() + cover.rain() + cover.thunder() > before.amount() + before.rain() + before.thunder());
			before = cover;
		}
	}
}
